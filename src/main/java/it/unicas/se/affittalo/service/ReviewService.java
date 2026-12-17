package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ReviewException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;

/**
 * Reviews of a concluded rental and the average rating of a user (task #207,
 * user story #160, criteria 1, 2, 4, 5, 6, 7, 8 and 10).
 *
 * <h2>Who reviews whom</h2>
 * <p>Both sides of a booking can review (criterion 2): the renter from
 * «Richieste inviate» reviews the owner of the item, the owner from
 * «Richieste ricevute» reviews the renter. The author is always the
 * logged-in user, the recipient is the other side of the booking: the
 * screen passes only the booking, the rating and the comment.
 *
 * <h2>When a rental is concluded</h2>
 * <p>Criterion 1: when both sides have confirmed the end, or by itself 14
 * days after the end date. Both ways end in the status COMPLETED
 * («Conclusa», user story #155), so here it is enough to look at the status.
 *
 * <h2>The steps of {@link #review}</h2>
 * <ol>
 *   <li>without a database: somebody logged in, a rating from 1 to 5
 *       (criterion 4), a comment of at most 500 characters (criterion 5);</li>
 *   <li>in one transaction, with the same {@link TransactionTemplate} as
 *       {@link BookingService}: the booking is read again from the database,
 *       so the checks use its current status and not the copy on the
 *       screen; the user must be one of its two sides; it must be COMPLETED
 *       (criterion 7); the user must not have reviewed it yet (criterion 6);
 *       then the review is saved with saveAndFlush;</li>
 *   <li>the review is returned only after the save: the screen shows
 *       «Recensione pubblicata» ({@link #PUBLISHED}) only then. If the
 *       database cannot be reached the transaction is rolled back and
 *       {@link DatabaseUnavailableException} is thrown (criterion 10).</li>
 * </ol>
 */
@Service
public class ReviewService {

    /** Criterion 4: no rating chosen, or a rating outside 1-5. */
    public static final String CHOOSE_RATING = "Scegli un voto da 1 a 5";

    /** Criterion 5. */
    public static final String COMMENT_TOO_LONG = "Il commento supera i " + Review.MAX_COMMENT_LENGTH + " caratteri";

    /** Criterion 6: the same side reviews the same rental a second time. */
    public static final String ALREADY_REVIEWED = "Hai già recensito questo noleggio";

    /** Criterion 7: the rental is not COMPLETED («Conclusa»). */
    public static final String NOT_CONCLUDED = "Puoi recensire solo un noleggio concluso";

    /** Criterion 10: shown by the screen once {@link #review} has returned. */
    public static final String PUBLISHED = "Recensione pubblicata";

    /** Criterion 9: shown in the public profile of a user without reviews. */
    public static final String NO_REVIEWS = "Nessuna recensione";

    /**
     * Not written in the criteria: the «Recensisci» button is only on one's
     * own requests, this is the same rule checked again in the service.
     */
    public static final String NOT_YOUR_RENTAL = "Puoi recensire solo i tuoi noleggi";

    /** Not written in the criteria: as above, the screens never call the service without a user. */
    public static final String NOT_LOGGED_IN = "Accedi per recensire un noleggio";

    private final ReviewRepository reviews;
    private final BookingRepository bookings;
    private final AuthService auth;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    public ReviewService(ReviewRepository reviews, BookingRepository bookings, AuthService auth,
                         PlatformTransactionManager transactionManager) {
        this(reviews, bookings, auth, transactionManager, Clock.systemDefaultZone());
    }

    /** For the tests: a fixed clock gives a known {@code createdAt}. */
    ReviewService(ReviewRepository reviews, BookingRepository bookings, AuthService auth,
                  PlatformTransactionManager transactionManager, Clock clock) {
        this.reviews = reviews;
        this.bookings = bookings;
        this.auth = auth;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * True if the logged-in user can press «Recensisci» on this booking
     * (criterion 2): it is COMPLETED («Conclusa») and the user is its renter
     * or the owner of the item.
     *
     * <p>Like {@code BookingService.canPay} it reads only the booking in
     * memory, with no query, because the screen calls it for every row.
     * It does not look at criterion 6 on purpose: a user who has already
     * reviewed still finds the button active and, pressing it, reads
     * «Hai già recensito questo noleggio», which is the text the criterion
     * asks for. {@link #review} checks everything again on the database.
     */
    public boolean canReview(Booking booking) {
        if (booking == null || booking.getStatus() != BookingStatus.COMPLETED) {
            return false;
        }
        Optional<User> user = auth.currentUser();
        return user.isPresent() && isOneOfTheSides(user.get(), booking);
    }

    /**
     * Publishes the review of the logged-in user on this booking.
     *
     * @param booking the rental, as shown on the screen
     * @param rating  from 1 to 5; null when no star was chosen
     * @param comment optional: null, empty or only spaces mean no comment
     * @return the saved review, with its id, author and recipient
     * @throws ReviewException with the exact text of criteria 4, 5, 6 or 7,
     *         or if nobody is logged in or the booking is not theirs
     * @throws DatabaseUnavailableException if the database cannot be reached
     *         or the save fails: nothing is saved (criterion 10)
     */
    public Review review(Booking booking, Integer rating, String comment) throws ReviewException {
        User author = auth.currentUser().orElse(null);
        if (author == null) {
            throw new ReviewException(NOT_LOGGED_IN);
        }
        if (booking == null || booking.getId() == null) {
            throw new ReviewException(NOT_YOUR_RENTAL);
        }
        // Criteria 4 and 5: the form, checked before touching the database.
        if (rating == null || !Review.isValidRating(rating)) {
            throw new ReviewException(CHOOSE_RATING);
        }
        if (!Review.isValidComment(comment)) {
            throw new ReviewException(COMMENT_TOO_LONG);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            return transaction.execute(status -> {
                Booking current = bookings.findById(booking.getId()).orElse(null);
                if (current == null || !isOneOfTheSides(author, current)) {
                    throw new Refused(NOT_YOUR_RENTAL);
                }
                // Criterion 7, on the status saved in the database.
                if (current.getStatus() != BookingStatus.COMPLETED) {
                    throw new Refused(NOT_CONCLUDED);
                }
                // Criterion 6: asked before saving, so the user reads the text.
                if (reviews.existsByBookingIdAndAuthorId(current.getId(), author.getId())) {
                    throw new Refused(ALREADY_REVIEWED);
                }
                User recipient = otherSide(author, current);
                return reviews.saveAndFlush(new Review(current, author, recipient, rating, comment, now));
            });
        } catch (Refused refused) {
            throw new ReviewException(refused.getMessage());
        } catch (DataIntegrityViolationException twoAtTheSameTime) {
            // The only constraint that can still fail here is the UNIQUE
            // (booking_id, author_id): the rating, the comment and the two
            // sides were checked above. It happens if the same user saves
            // twice at the same moment (two windows): criterion 6 again.
            throw new ReviewException(ALREADY_REVIEWED);
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The reviews received by the user, from the most recent (criterion 8).
     * Empty if the user has none (criterion 9).
     *
     * @throws DatabaseUnavailableException if the database cannot be reached
     */
    public List<Review> reviewsOf(User user) {
        if (user == null || user.getId() == null) {
            return List.of();
        }
        try {
            return reviews.findReceived(user.getId());
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The average rating received by the user, rounded to one decimal
     * (criterion 8): 4.25 becomes 4.3, 4.24 becomes 4.2. Empty if the user
     * has no reviews (criterion 9).
     *
     * @throws DatabaseUnavailableException if the database cannot be reached
     */
    public Optional<BigDecimal> averageOf(User user) {
        if (user == null || user.getId() == null) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(reviews.averageRating(user.getId())).map(ReviewService::oneDecimal);
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * How many reviews the user has received: the «(12 recensioni)» of criterion 8.
     *
     * @throws DatabaseUnavailableException if the database cannot be reached
     */
    public long countOf(User user) {
        if (user == null || user.getId() == null) {
            return 0;
        }
        try {
            return reviews.countByRecipientId(user.getId());
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The line of the public profile (task #209): «4,5 ★ (12 recensioni)»
     * (criterion 8) or «Nessuna recensione» (criterion 9).
     *
     * @throws DatabaseUnavailableException if the database cannot be reached
     */
    public String ratingLineOf(User user) {
        Optional<BigDecimal> average = averageOf(user);
        if (average.isEmpty()) {
            return NO_REVIEWS;
        }
        return ratingLine(average.get(), countOf(user));
    }

    /**
     * The text of criterion 8 from an average already rounded and a count:
     * decimal comma, as everywhere in the app, and «1 recensione» in the
     * singular. With no reviews, «Nessuna recensione».
     */
    static String ratingLine(BigDecimal average, long count) {
        if (average == null || count == 0) {
            return NO_REVIEWS;
        }
        String number = oneDecimal(average).toPlainString().replace('.', ',');
        String reviewsWord = count == 1 ? "recensione" : "recensioni";
        return number + " ★ (" + count + " " + reviewsWord + ")";
    }

    /** One decimal, half up: 4.25 → 4.3. From a Double through its text, so 4.45 stays 4.45 and becomes 4.5. */
    private static BigDecimal oneDecimal(Double average) {
        return oneDecimal(BigDecimal.valueOf(average));
    }

    private static BigDecimal oneDecimal(BigDecimal average) {
        return average.setScale(1, RoundingMode.HALF_UP);
    }

    /** True if the user is the renter of the booking or the owner of its item. Compared by id. */
    private static boolean isOneOfTheSides(User user, Booking booking) {
        return isSame(user, booking.getRenter()) || isSame(user, booking.getItem().getOwner());
    }

    /** The other side of the booking: the owner if the author is the renter, otherwise the renter. */
    private static User otherSide(User author, Booking booking) {
        if (isSame(author, booking.getRenter())) {
            return booking.getItem().getOwner();
        }
        return booking.getRenter();
    }

    private static boolean isSame(User one, User other) {
        return one != null && other != null && one.getId() != null && one.getId().equals(other.getId());
    }

    /**
     * A refusal found inside the transaction. TransactionTemplate lets only
     * unchecked exceptions out, and rolls back on them: this one carries the
     * text out of the lambda, where it becomes a {@link ReviewException}.
     * As {@code BookingService.Refused}.
     */
    private static final class Refused extends RuntimeException {
        Refused(String message) {
            super(message, null, false, false);
        }
    }
}
