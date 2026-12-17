package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The rules of {@link Review} (task #206, user story #160, criteria 3 and 6),
 * without Spring and without a database. The texts the user reads are tested
 * on the service (tasks #207 and #208).
 */
@DisplayName("Review")
class ReviewTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 18, 30);

    private User mario;   // owner of the drill
    private User laura;   // renter
    private User anna;    // not part of the booking
    private Booking booking;

    @BeforeEach
    void setUp() {
        mario = user(1L, "Mario", "mario@example.com");
        laura = user(2L, "Laura", "laura@example.com");
        anna = user(3L, "Anna", "anna@example.com");
        Item drill = new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, DIY, CASSINO);
        booking = new Booking(drill, laura, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));
    }

    private static User user(Long id, String firstName, String email) {
        User user = new User(firstName, "Rossi", email, "hash", CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    @DisplayName("keeps booking, author, recipient, rating, comment and date")
    void keepsItsValues() {
        Review review = new Review(booking, laura, mario, 4, "Tutto perfetto", NOW);

        assertEquals(booking, review.getBooking());
        assertEquals(laura, review.getAuthor());
        assertEquals(mario, review.getRecipient());
        assertEquals(4, review.getRating());
        assertEquals("Tutto perfetto", review.getComment());
        assertEquals(NOW, review.getCreatedAt());
    }

    @Test
    @DisplayName("criterion 2: the owner can review the renter too")
    void ownerReviewsRenter() {
        Review review = new Review(booking, mario, laura, 5, null, NOW);

        assertEquals(mario, review.getAuthor());
        assertEquals(laura, review.getRecipient());
    }

    @ParameterizedTest(name = "rating {0} is accepted")
    @ValueSource(ints = {1, 2, 3, 4, 5})
    @DisplayName("criterion 3: every rating from 1 to 5 is accepted")
    void ratingsFromOneToFiveAreAccepted(int rating) {
        assertTrue(Review.isValidRating(rating));
        assertEquals(rating, new Review(booking, laura, mario, rating, null, NOW).getRating());
    }

    @ParameterizedTest(name = "rating {0} is refused")
    @ValueSource(ints = {0, 6, -1})
    @DisplayName("criterion 3: a rating outside 1..5 is refused (0 = no rating chosen)")
    void ratingsOutsideTheRangeAreRefused(int rating) {
        assertFalse(Review.isValidRating(rating));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, mario, rating, null, NOW));
    }

    @Test
    @DisplayName("criterion 3: the comment is optional, null stays null")
    void commentIsOptional() {
        assertNull(new Review(booking, laura, mario, 3, null, NOW).getComment());
    }

    @Test
    @DisplayName("an empty comment or one of only spaces is saved as no comment")
    void blankCommentBecomesNull() {
        assertNull(new Review(booking, laura, mario, 3, "", NOW).getComment());
        assertNull(new Review(booking, laura, mario, 3, "   \n", NOW).getComment());
    }

    @Test
    @DisplayName("criterion 3: a comment of exactly 500 characters is accepted")
    void commentOf500IsAccepted() {
        String comment = "a".repeat(500);

        assertTrue(Review.isValidComment(comment));
        assertEquals(comment, new Review(booking, laura, mario, 3, comment, NOW).getComment());
    }

    @Test
    @DisplayName("criterion 5: a comment of 501 characters is refused")
    void commentOf501IsRefused() {
        String comment = "a".repeat(501);

        assertFalse(Review.isValidComment(comment));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, mario, 3, comment, NOW));
    }

    @Test
    @DisplayName("an emoji counts as one character, as on MySQL")
    void emojiCountsAsOneCharacter() {
        String comment = "😀".repeat(500);   // 1000 chars in Java, 500 characters for a person

        assertTrue(Review.isValidComment(comment));
    }

    @Test
    @DisplayName("a user who is not part of the booking can neither write nor receive the review")
    void outsiderIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, anna, mario, 3, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, anna, 3, null, NOW));
    }

    @Test
    @DisplayName("a review to oneself is refused")
    void reviewToOneselfIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, laura, 3, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, mario, mario, 3, null, NOW));
    }

    @Test
    @DisplayName("null values are refused")
    void nullsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Review(null, laura, mario, 3, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, null, mario, 3, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, null, 3, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Review(booking, laura, mario, 3, null, null));
    }
}
