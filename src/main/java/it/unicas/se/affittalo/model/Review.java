package it.unicas.se.affittalo.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.Check;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A review that one side of a concluded rental writes about the other side
 * (user story #160, task #206).
 *
 * <h2>Who writes to whom</h2>
 * <p>Both sides of a booking can review: the renter reviews the owner from
 * «Richieste inviate», the owner reviews the renter from «Richieste
 * ricevute» (criterion 2). So {@code author} and {@code recipient} are the
 * renter and the owner of the item, in one order or the other. The
 * constructor refuses any other pair.
 *
 * <p>{@code recipient} could be worked out from the booking and the author,
 * but the public profile (criterion 8) asks "all the reviews received by this
 * user": with the column the query is a simple {@code where recipient_id = ?},
 * with an index. The constructor makes sure that the two never disagree.
 *
 * <h2>The rules, checked twice</h2>
 * <p>As in {@link Message}: the constructor refuses wrong values, and the
 * database refuses them again.
 * <ul>
 *   <li>criterion 3: a CHECK keeps the rating between 1 and 5; the comment is
 *       optional (nullable) and VARCHAR(500);</li>
 *   <li>criterion 6: the UNIQUE constraint on {@code (booking_id, author_id)}
 *       lets each side review the same booking only once. The renter and the
 *       owner are two different authors, so one booking has at most two
 *       reviews.</li>
 * </ul>
 * <p>The texts the user reads («Scegli un voto da 1 a 5», «Il commento supera
 * i 500 caratteri», «Hai già recensito questo noleggio», «Puoi recensire solo
 * un noleggio concluso») belong to the service (task #207): here a wrong
 * value is a programming error. The rule "only a concluded booking" is also
 * left to the service, because it depends on the status of the booking at the
 * moment of the review, not on the review itself.
 *
 * <p>The index {@code idx_reviews_recipient} follows the query of the public
 * profile: the reviews of a user, from the most recent.
 */
@Entity
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uk_reviews_booking_author",
                columnNames = {"booking_id", "author_id"}),
        indexes = @Index(name = "idx_reviews_recipient", columnList = "recipient_id, created_at"))
@Check(name = "ck_reviews_rating", constraints = "rating between 1 and 5")
@Check(name = "ck_reviews_not_self", constraints = "author_id <> recipient_id")
public class Review {

    /** Criterion 3: from 1 to 5 stars. */
    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;

    /** Criterion 3: up to 500 characters, the 501st is refused. */
    public static final int MAX_COMMENT_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "booking_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reviews_booking"))
    private Booking booking;

    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reviews_author"))
    private User author;

    @ManyToOne(optional = false)
    @JoinColumn(name = "recipient_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reviews_recipient"))
    private User recipient;

    /** From 1 to 5, see the CHECK {@code ck_reviews_rating}. */
    @Column(name = "rating", nullable = false)
    private int rating;

    /** Optional: null when the author wrote nothing. VARCHAR(500), characters on MySQL utf8mb4. */
    @Column(name = "comment", length = MAX_COMMENT_LENGTH)
    private String comment;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Required by JPA. */
    protected Review() {
    }

    /**
     * @param comment   optional: null, empty or only spaces are saved as null
     * @param createdAt when the review was published; the service passes the
     *                  current time, the tests can pass any date to check the order
     * @throws IllegalArgumentException if a value is null, the rating is not
     *         between 1 and 5, the comment is longer than 500 characters, or
     *         author and recipient are not the two sides of the booking
     */
    public Review(Booking booking, User author, User recipient, int rating, String comment,
                  LocalDateTime createdAt) {
        if (booking == null || author == null || recipient == null || createdAt == null) {
            throw new IllegalArgumentException("booking, author, recipient and createdAt must not be null");
        }
        if (!isValidRating(rating)) {
            throw new IllegalArgumentException("the rating must be between " + MIN_RATING + " and " + MAX_RATING);
        }
        if (!isValidComment(comment)) {
            throw new IllegalArgumentException("the comment must not exceed " + MAX_COMMENT_LENGTH + " characters");
        }
        if (!areTheTwoSides(booking, author, recipient)) {
            throw new IllegalArgumentException("author and recipient must be the renter and the owner of the booking");
        }
        this.booking = booking;
        this.author = author;
        this.recipient = recipient;
        this.rating = rating;
        this.comment = normalize(comment);
        this.createdAt = createdAt;
    }

    /** Criterion 3: from 1 to 5 stars. The service (task #207) uses it for «Scegli un voto da 1 a 5». */
    public static boolean isValidRating(int rating) {
        return rating >= MIN_RATING && rating <= MAX_RATING;
    }

    /**
     * Criterion 3: no comment, or at most 500 characters. The service uses it
     * for «Il commento supera i 500 caratteri». Characters are counted as in
     * {@link Message#length(String)}: an emoji counts as one, as on MySQL.
     */
    public static boolean isValidComment(String comment) {
        return comment == null || Message.length(comment) <= MAX_COMMENT_LENGTH;
    }

    /**
     * True if one of the two users is the renter of the booking and the other
     * is the owner of the item. Renter and owner are never the same user
     * (the owner cannot book their own item), so this also excludes a review
     * written to oneself.
     */
    static boolean areTheTwoSides(Booking booking, User author, User recipient) {
        User renter = booking.getRenter();
        User owner = booking.getItem().getOwner();
        return (isSame(author, renter) && isSame(recipient, owner))
                || (isSame(author, owner) && isSame(recipient, renter));
    }

    /** Same object, or the same row of {@code users}. */
    private static boolean isSame(User one, User other) {
        return one == other || (one.getId() != null && one.getId().equals(other.getId()));
    }

    /** An empty comment or one of only spaces is no comment: null in the database. */
    private static String normalize(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        return comment;
    }

    public Long getId() {
        return id;
    }

    public Booking getBooking() {
        return booking;
    }

    public User getAuthor() {
        return author;
    }

    public User getRecipient() {
        return recipient;
    }

    public int getRating() {
        return rating;
    }

    /** Null when the author wrote no comment. */
    public String getComment() {
        return comment;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** Same id, same row. See {@link City#equals(Object)}. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Review review && id != null && id.equals(review.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return Review.class.hashCode();
    }

    @Override
    public String toString() {
        return "Review[" + id + ", " + createdAt + ", " + rating + " stars]";
    }
}
