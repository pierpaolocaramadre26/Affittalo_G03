package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.ReviewException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Task #208: the cases of the task, one test each and in the same order, on a
 * real H2 database through {@link ReviewService} (user story #160).
 *
 * <ol>
 *   <li>concluded rental → allowed (the Definition of Done asks for this test);</li>
 *   <li>not concluded → «Puoi recensire solo un noleggio concluso»;</li>
 *   <li>second review by the same side → «Hai già recensito questo noleggio»;</li>
 *   <li>no rating → «Scegli un voto da 1 a 5»;</li>
 *   <li>ratings 0 and 6 refused;</li>
 *   <li>comment of 500 characters allowed, of 501 → «Il commento supera i 500 caratteri»;</li>
 *   <li>average with one decimal;</li>
 *   <li>no reviews.</li>
 * </ol>
 *
 * <p>Every refusal also checks that nothing is in the table. The rentals are
 * concluded the way the app concludes them (criterion 1): confirmed, paid,
 * and the end confirmed by both sides. The transaction of the test is off,
 * as in {@link ReviewServiceH2Test}: what the service commits is really saved
 * and {@link #cleanUp()} deletes it.
 */
@DataJpaTest
@Import({ ReviewService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#208 Regole delle recensioni su H2 (storia #160)")
class ReviewRulesH2Test {

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private AuthService auth;

    @Autowired
    private ReviewRepository reviews;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private ItemRepository items;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    private User mario;   // owner of the drill
    private User laura;   // renter
    private User anna;    // another renter
    private Item drill;

    @BeforeEach
    void setUp() {
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        laura = users.save(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
        anna = users.save(new User("Anna", "Verdi", "anna@example.com", HASH, cassino));
        drill = items.save(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20.00"), mario, diy,
                cassino));
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        reviews.deleteAll();
        bookings.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    // 1 -------------------------------------------------------------------

    @Test
    @DisplayName("1. noleggio concluso → recensione ammessa e salvata nel database")
    void concludedRentalAllowed() throws ReviewException {
        Booking rental = concluded(laura);
        auth.signIn(laura);

        Review saved = reviewService.review(rental, 5, "Trapano perfetto");

        assertNotNull(saved.getId());
        Review inDatabase = reviews.findById(saved.getId()).orElseThrow();
        assertEquals(rental.getId(), inDatabase.getBooking().getId());
        assertEquals(laura.getId(), inDatabase.getAuthor().getId());
        assertEquals(mario.getId(), inDatabase.getRecipient().getId());
        assertEquals(5, inDatabase.getRating());
        assertEquals("Trapano perfetto", inDatabase.getComment());
    }

    // 2 -------------------------------------------------------------------

    @ParameterizedTest(name = "stato {0} → «Puoi recensire solo un noleggio concluso»")
    @ValueSource(strings = { "PENDING", "CONFIRMED", "REJECTED", "IN_PROGRESS", "CANCELLED" })
    @DisplayName("2. noleggio non concluso → «Puoi recensire solo un noleggio concluso»")
    void notConcludedRefused(String status) {
        Booking rental = bookings.save(withStatus(BookingStatus.valueOf(status)));
        auth.signIn(laura);

        assertRefused("Puoi recensire solo un noleggio concluso", () -> reviewService.review(rental, 5, null));
        assertEquals(0, reviews.count());
    }

    @Test
    @DisplayName("2. fine confermata da una sola parte: non è ancora concluso")
    void endConfirmedByOneSideOnly() {
        Booking booking = paid(laura);
        booking.confirmEndByOwner(LocalDate.now());
        Booking rental = bookings.save(booking);
        assertEquals(BookingStatus.CONFIRMED, rental.getStatus());
        auth.signIn(laura);

        assertRefused("Puoi recensire solo un noleggio concluso", () -> reviewService.review(rental, 5, null));
        assertEquals(0, reviews.count());
    }

    // 3 -------------------------------------------------------------------

    @Test
    @DisplayName("3. seconda recensione della stessa parte → «Hai già recensito questo noleggio», resta la prima")
    void secondReviewBySameSideRefused() throws ReviewException {
        Booking rental = concluded(laura);
        auth.signIn(laura);
        reviewService.review(rental, 5, "Prima");

        assertRefused("Hai già recensito questo noleggio", () -> reviewService.review(rental, 1, "Seconda"));

        assertEquals(1, reviews.count());
        assertEquals("Prima", reviews.findAll().get(0).getComment());
    }

    @Test
    @DisplayName("3. l'altra parte può ancora recensire lo stesso noleggio")
    void otherSideStillAllowed() throws ReviewException {
        Booking rental = concluded(laura);
        auth.signIn(laura);
        reviewService.review(rental, 5, null);

        auth.signIn(mario);
        Review fromOwner = reviewService.review(rental, 4, null);

        assertEquals(laura.getId(), fromOwner.getRecipient().getId());
        assertEquals(2, reviews.count());
    }

    // 4 -------------------------------------------------------------------

    @Test
    @DisplayName("4. voto mancante → «Scegli un voto da 1 a 5»")
    void missingRatingRefused() {
        Booking rental = concluded(laura);
        auth.signIn(laura);

        assertRefused("Scegli un voto da 1 a 5", () -> reviewService.review(rental, null, "Bene"));
        assertEquals(0, reviews.count());
    }

    // 5 -------------------------------------------------------------------

    @ParameterizedTest(name = "voto {0} → «Scegli un voto da 1 a 5»")
    @ValueSource(ints = { 0, 6 })
    @DisplayName("5. voto 0 e 6 rifiutati")
    void ratingZeroAndSixRefused(int rating) {
        Booking rental = concluded(laura);
        auth.signIn(laura);

        assertRefused("Scegli un voto da 1 a 5", () -> reviewService.review(rental, rating, null));
        assertEquals(0, reviews.count());
    }

    // 6 -------------------------------------------------------------------

    @Test
    @DisplayName("6. commento di 500 caratteri ammesso, salvato intero")
    void commentOf500Allowed() throws ReviewException {
        Booking rental = concluded(laura);
        auth.signIn(laura);
        String comment = "a".repeat(500);

        Review saved = reviewService.review(rental, 4, comment);

        assertEquals(comment, reviews.findById(saved.getId()).orElseThrow().getComment());
    }

    @Test
    @DisplayName("6. commento di 501 caratteri → «Il commento supera i 500 caratteri»")
    void commentOf501Refused() {
        Booking rental = concluded(laura);
        auth.signIn(laura);

        assertRefused("Il commento supera i 500 caratteri", () -> reviewService.review(rental, 4, "a".repeat(501)));
        assertEquals(0, reviews.count());
    }

    // 7 -------------------------------------------------------------------

    @Test
    @DisplayName("7. media con un decimale: 5, 4, 4 → 4,3 ★ (3 recensioni)")
    void averageWithOneDecimal() throws ReviewException {
        reviewFromRenter(laura, 5);
        reviewFromRenter(anna, 4);
        reviewFromRenter(anna, 4);

        // (5 + 4 + 4) / 3 = 4.333... → 4.3
        assertEquals(new BigDecimal("4.3"), reviewService.averageOf(mario).orElseThrow());
        assertEquals(3, reviewService.countOf(mario));
        assertEquals("4,3 ★ (3 recensioni)", reviewService.ratingLineOf(mario));
    }

    @Test
    @DisplayName("7. media che finisce in 5 arrotondata per eccesso: 5, 4, 4, 4 → 4,3")
    void averageRoundedHalfUp() throws ReviewException {
        reviewFromRenter(laura, 5);
        reviewFromRenter(anna, 4);
        reviewFromRenter(anna, 4);
        reviewFromRenter(anna, 4);

        // (5 + 4 + 4 + 4) / 4 = 4.25 → 4.3, not 4.2
        assertEquals(new BigDecimal("4.3"), reviewService.averageOf(mario).orElseThrow());
        assertEquals("4,3 ★ (4 recensioni)", reviewService.ratingLineOf(mario));
    }

    @Test
    @DisplayName("7. la media conta solo le recensioni ricevute, non quelle scritte")
    void averageOnlyOfReceivedReviews() throws ReviewException {
        Booking rental = concluded(laura);
        auth.signIn(laura);
        reviewService.review(rental, 2, null);   // Laura → Mario
        auth.signIn(mario);
        reviewService.review(rental, 5, null);   // Mario → Laura

        assertEquals(new BigDecimal("2.0"), reviewService.averageOf(mario).orElseThrow());
        assertEquals(new BigDecimal("5.0"), reviewService.averageOf(laura).orElseThrow());
    }

    // 8 -------------------------------------------------------------------

    @Test
    @DisplayName("8. nessuna recensione → «Nessuna recensione», niente media, elenco vuoto")
    void noReviews() {
        assertTrue(reviewService.averageOf(mario).isEmpty());
        assertEquals(0, reviewService.countOf(mario));
        assertTrue(reviewService.reviewsOf(mario).isEmpty());
        assertEquals("Nessuna recensione", reviewService.ratingLineOf(mario));
    }

    @Test
    @DisplayName("8. una recensione rifiutata non conta: resta «Nessuna recensione»")
    void refusedReviewDoesNotCount() {
        Booking rental = bookings.save(withStatus(BookingStatus.CONFIRMED));
        auth.signIn(laura);

        assertThrows(ReviewException.class, () -> reviewService.review(rental, 5, null));

        assertEquals("Nessuna recensione", reviewService.ratingLineOf(mario));
        assertNull(reviews.averageRating(mario.getId()));
    }

    // helpers ---------------------------------------------------------------

    private static void assertRefused(String text, Executable call) {
        ReviewException error = assertThrows(ReviewException.class, call);
        assertEquals(text, error.getMessage());
    }

    /** A new concluded rental of the drill by {@code renter}, reviewed by the renter with {@code rating}. */
    private void reviewFromRenter(User renter, int rating) throws ReviewException {
        Booking rental = concluded(renter);
        auth.signIn(renter);
        reviewService.review(rental, rating, null);
    }

    /** A request of the drill for three days, from 20 days ago: still PENDING. */
    private Booking request(User renter) {
        LocalDate start = LocalDate.now().minusDays(20);
        return new Booking(drill, renter, start, start.plusDays(2));
    }

    /** Confirmed by the owner and paid by the renter, the end not confirmed yet. */
    private Booking paid(User renter) {
        Booking booking = request(renter);
        booking.confirm();
        booking.pay();
        return booking;
    }

    /** Criterion 1 of #160: both sides confirm the end, the rental becomes «Conclusa». Saved. */
    private Booking concluded(User renter) {
        Booking booking = paid(renter);
        booking.confirmEndByOwner(LocalDate.now());
        booking.confirmEndByRenter(LocalDate.now());
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        return bookings.save(booking);
    }

    /**
     * Laura's request in the given status, not saved. PENDING, CONFIRMED and
     * REJECTED go through the methods of Booking; IN_PROGRESS and CANCELLED
     * have no method yet, so the field is set directly.
     */
    private Booking withStatus(BookingStatus status) {
        Booking booking = request(laura);
        switch (status) {
            case PENDING -> { }
            case CONFIRMED -> booking.confirm();
            case REJECTED -> booking.reject();
            default -> ReflectionTestUtils.setField(booking, "status", status);
        }
        return booking;
    }
}
