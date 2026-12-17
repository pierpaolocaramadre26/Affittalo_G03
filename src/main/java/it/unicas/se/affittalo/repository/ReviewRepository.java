package it.unicas.se.affittalo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.Review;

/**
 * The reviews (user story #160, task #206). The rules and the texts for the
 * user are in the service (task #207); here there are only the queries the
 * service and the public profile (task #209) need.
 */
public interface ReviewRepository extends JpaRepository<Review, Long> {

    /**
     * Whether {@code authorId} has already reviewed the booking (criterion 6,
     * «Hai già recensito questo noleggio»). The service asks before saving;
     * the UNIQUE constraint {@code (booking_id, author_id)} refuses the second
     * review anyway, even if two saves arrive at the same moment.
     */
    boolean existsByBookingIdAndAuthorId(Long bookingId, Long authorId);

    /**
     * The reviews received by a user, from the most recent (criterion 8).
     * Two reviews with the same date and time: the last one saved comes first.
     * The author is loaded together, because the profile shows their name.
     */
    @EntityGraph(attributePaths = {"author"})
    @Query("""
            select r
            from Review r
            where r.recipient.id = :recipientId
            order by r.createdAt desc, r.id desc
            """)
    List<Review> findReceived(@Param("recipientId") Long recipientId);

    /** How many reviews a user has received: the «(12 recensioni)» of criterion 8. */
    long countByRecipientId(Long recipientId);

    /**
     * The average rating received by a user, not rounded: the service rounds
     * it to one decimal for «4,5 ★» (criterion 8). Null when the user has no
     * reviews (criterion 9, «Nessuna recensione»).
     *
     * <p>{@code avg} of an integer column gives a {@code Double} in JPQL.
     */
    @Query("select avg(r.rating) from Review r where r.recipient.id = :recipientId")
    Double averageRating(@Param("recipientId") Long recipientId);
}
