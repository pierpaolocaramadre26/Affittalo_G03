package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import jakarta.persistence.PersistenceException;

/**
 * The table {@code reviews} and {@link ReviewRepository} on an in-memory H2
 * database (task #206, user story #160, criteria 3 and 6).
 *
 * <p>Done when the app starts on H2 with the table and its constraints: the
 * table is created by Hibernate from {@link Review}, as in the app, and the
 * constraints are checked here with native SQL that bypasses the Java code,
 * as in {@link SchemaConstraintsTest}: if a wrong row is refused, it is the
 * database that refuses it.
 *
 * <p>{@code @DataJpaTest} rolls back every test, so each starts from empty tables.
 */
@DataJpaTest
@DisplayName("ReviewRepository and the reviews table on H2 (task #206)")
class ReviewRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 18, 30);

    @Autowired
    private ReviewRepository reviews;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;   // owner of the drill and of the ladder
    private User laura;   // renter
    private User anna;    // another renter
    private Booking lauraDrill;
    private Booking annaLadder;

    @BeforeEach
    void setUp() {
        City cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = entityManager.persist(new Category("Fai da te"));
        mario = savedUser("Mario", "mario@example.com", cassino);
        laura = savedUser("Laura", "laura@example.com", cassino);
        anna = savedUser("Anna", "anna@example.com", cassino);
        Item drill = entityManager.persist(
                new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino));
        Item ladder = entityManager.persist(
                new Item("Scala", null, new BigDecimal("5.00"), new BigDecimal("20.00"), mario, diy, cassino));
        lauraDrill = entityManager.persist(
                new Booking(drill, laura, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3)));
        annaLadder = entityManager.persist(
                new Booking(ladder, anna, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6)));
        entityManager.flush();
    }

    private User savedUser(String firstName, String email, City city) {
        return entityManager.persist(new User(firstName, "Rossi", email,
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", city));
    }

    private Review saved(Booking booking, User author, User recipient, int rating, LocalDateTime createdAt) {
        return reviews.saveAndFlush(new Review(booking, author, recipient, rating, null, createdAt));
    }

    @Nested
    @DisplayName("The repository")
    class Queries {

        @Test
        @DisplayName("saves a review and reads it back with all its values")
        void savesAndReadsBack() {
            Review review = reviews.saveAndFlush(new Review(lauraDrill, laura, mario, 4, "Trapano come nuovo", NOW));
            entityManager.clear();

            Review found = reviews.findById(review.getId()).orElseThrow();
            assertEquals(lauraDrill.getId(), found.getBooking().getId());
            assertEquals(laura.getId(), found.getAuthor().getId());
            assertEquals(mario.getId(), found.getRecipient().getId());
            assertEquals(4, found.getRating());
            assertEquals("Trapano come nuovo", found.getComment());
            assertEquals(NOW, found.getCreatedAt());
        }

        @Test
        @DisplayName("a review without comment is saved with comment null")
        void reviewWithoutComment() {
            Review review = saved(lauraDrill, laura, mario, 5, NOW);
            entityManager.clear();

            assertNull(reviews.findById(review.getId()).orElseThrow().getComment());
        }

        @Test
        @DisplayName("criterion 6: existsByBookingIdAndAuthorId finds only the author who has already reviewed")
        void existsByBookingAndAuthor() {
            saved(lauraDrill, laura, mario, 4, NOW);

            assertTrue(reviews.existsByBookingIdAndAuthorId(lauraDrill.getId(), laura.getId()));
            assertFalse(reviews.existsByBookingIdAndAuthorId(lauraDrill.getId(), mario.getId()));
            assertFalse(reviews.existsByBookingIdAndAuthorId(annaLadder.getId(), laura.getId()));
        }

        @Test
        @DisplayName("criterion 8: findReceived gives the reviews of one user, from the most recent")
        void findReceivedFromTheMostRecent() {
            Review older = saved(lauraDrill, laura, mario, 3, NOW.minusDays(2));
            Review newer = saved(annaLadder, anna, mario, 5, NOW);
            saved(lauraDrill, mario, laura, 4, NOW.minusDays(1));   // received by Laura, not by Mario

            List<Review> received = reviews.findReceived(mario.getId());

            assertEquals(List.of(newer.getId(), older.getId()), received.stream().map(Review::getId).toList());
        }

        @Test
        @DisplayName("criterion 8: with the same date and time, the last one saved comes first")
        void sameTimeLastSavedFirst() {
            Review first = saved(lauraDrill, laura, mario, 3, NOW);
            Review second = saved(annaLadder, anna, mario, 5, NOW);

            assertEquals(List.of(second.getId(), first.getId()),
                    reviews.findReceived(mario.getId()).stream().map(Review::getId).toList());
        }

        @Test
        @DisplayName("criterion 8: count and average of the ratings received")
        void countAndAverage() {
            saved(lauraDrill, laura, mario, 4, NOW);
            saved(annaLadder, anna, mario, 5, NOW);
            saved(lauraDrill, mario, laura, 2, NOW);   // received by Laura: not counted for Mario

            assertEquals(2, reviews.countByRecipientId(mario.getId()));
            assertEquals(4.5, reviews.averageRating(mario.getId()), 0.0001);
        }

        @Test
        @DisplayName("criterion 9: a user without reviews has count 0, average null and an empty list")
        void noReviews() {
            assertEquals(0, reviews.countByRecipientId(anna.getId()));
            assertNull(reviews.averageRating(anna.getId()));
            assertTrue(reviews.findReceived(anna.getId()).isEmpty());
        }
    }

    @Nested
    @DisplayName("The constraints of the table")
    class Constraints {

        private void insert(Long booking, Long author, Long recipient, int rating, String comment) {
            entityManager.getEntityManager()
                    .createNativeQuery("INSERT INTO reviews (booking_id, author_id, recipient_id, rating, comment, "
                            + "created_at) VALUES (?1, ?2, ?3, ?4, ?5, CURRENT_TIMESTAMP)")
                    .setParameter(1, booking)
                    .setParameter(2, author)
                    .setParameter(3, recipient)
                    .setParameter(4, rating)
                    .setParameter(5, comment)
                    .executeUpdate();
        }

        private long countReviews() {
            return ((Number) entityManager.getEntityManager()
                    .createNativeQuery("SELECT COUNT(*) FROM reviews").getSingleResult()).longValue();
        }

        @Test
        @DisplayName("a valid row is accepted: the insert itself is not broken")
        void validRowIsAccepted() {
            insert(lauraDrill.getId(), laura.getId(), mario.getId(), 4, "ok");
            assertEquals(1, countReviews());
        }

        @ParameterizedTest(name = "rating {0} is refused")
        @ValueSource(ints = {0, 6, -1})
        @DisplayName("CHECK: a rating outside 1..5 is refused by the database (criterion 3)")
        void ratingOutsideTheRangeIsRefused(int rating) {
            assertThrows(PersistenceException.class,
                    () -> insert(lauraDrill.getId(), laura.getId(), mario.getId(), rating, null));
        }

        @Test
        @DisplayName("CHECK: ratings 1 and 5, the two ends, are accepted")
        void ratingsAtTheEndsAreAccepted() {
            insert(lauraDrill.getId(), laura.getId(), mario.getId(), 1, null);
            insert(lauraDrill.getId(), mario.getId(), laura.getId(), 5, null);
            assertEquals(2, countReviews());
        }

        @Test
        @DisplayName("VARCHAR(500): a comment of 501 characters is refused by the database (criterion 3)")
        void commentOf501IsRefused() {
            assertThrows(PersistenceException.class,
                    () -> insert(lauraDrill.getId(), laura.getId(), mario.getId(), 4, "a".repeat(501)));
        }

        @Test
        @DisplayName("VARCHAR(500): a comment of 500 characters is accepted")
        void commentOf500IsAccepted() {
            insert(lauraDrill.getId(), laura.getId(), mario.getId(), 4, "a".repeat(500));
            assertEquals(1, countReviews());
        }

        @Test
        @DisplayName("UNIQUE: the same author cannot review the same booking twice (criterion 6)")
        void secondReviewOfTheSameAuthorIsRefused() {
            insert(lauraDrill.getId(), laura.getId(), mario.getId(), 4, null);
            assertThrows(PersistenceException.class,
                    () -> insert(lauraDrill.getId(), laura.getId(), mario.getId(), 2, null));
        }

        @Test
        @DisplayName("UNIQUE: saving with JPA a second review of the same author is refused too")
        void secondReviewWithJpaIsRefused() {
            saved(lauraDrill, laura, mario, 4, NOW);
            assertThrows(DataIntegrityViolationException.class,
                    () -> saved(lauraDrill, laura, mario, 2, NOW));
        }

        @Test
        @DisplayName("UNIQUE: renter and owner can each review the same booking once")
        void bothSidesCanReview() {
            insert(lauraDrill.getId(), laura.getId(), mario.getId(), 4, null);
            insert(lauraDrill.getId(), mario.getId(), laura.getId(), 5, null);
            assertEquals(2, countReviews());
        }

        @Test
        @DisplayName("CHECK: a review to oneself is refused by the database")
        void reviewToOneselfIsRefused() {
            assertThrows(PersistenceException.class,
                    () -> insert(lauraDrill.getId(), laura.getId(), laura.getId(), 4, null));
        }

        @Test
        @DisplayName("NOT NULL: a review without rating is refused by the database")
        void missingRatingIsRefused() {
            assertThrows(PersistenceException.class, () -> entityManager.getEntityManager()
                    .createNativeQuery("INSERT INTO reviews (booking_id, author_id, recipient_id, created_at) "
                            + "VALUES (?1, ?2, ?3, CURRENT_TIMESTAMP)")
                    .setParameter(1, lauraDrill.getId())
                    .setParameter(2, laura.getId())
                    .setParameter(3, mario.getId())
                    .executeUpdate());
        }

        @Test
        @DisplayName("FOREIGN KEY: a review of a booking that does not exist is refused")
        void unknownBookingIsRefused() {
            assertThrows(PersistenceException.class,
                    () -> insert(999_999L, laura.getId(), mario.getId(), 4, null));
        }

        @Test
        @DisplayName("FOREIGN KEY: a review written by a user who does not exist is refused")
        void unknownAuthorIsRefused() {
            assertThrows(PersistenceException.class,
                    () -> insert(lauraDrill.getId(), 999_999L, mario.getId(), 4, null));
        }
    }
}
