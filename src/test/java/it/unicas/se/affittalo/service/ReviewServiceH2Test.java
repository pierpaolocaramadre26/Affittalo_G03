package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
 * {@link ReviewService} on H2 (task #207, user story #160): the review is
 * really saved, the checks read the status saved in the database, and the
 * average and the list come from the real queries of {@link ReviewRepository}.
 *
 * <p>As {@link BookingAgreedPriceH2Test}: the transaction of the test is
 * switched off, so what the service commits is really saved, and
 * {@link #cleanUp()} deletes it by hand.
 */
@DataJpaTest
@Import({ ReviewService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#207 ReviewService su H2 (storia #160)")
class ReviewServiceH2Test {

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

    private User mario;   // owner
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

    @Test
    @DisplayName("criteri 2 e 6: noleggiatore e proprietario recensiscono una volta ciascuno, la seconda è rifiutata")
    void bothSidesOnceEach() throws ReviewException {
        Booking rental = completed(laura);

        auth.signIn(laura);
        reviewService.review(rental, 5, "Tutto perfetto");
        auth.signIn(mario);
        reviewService.review(rental, 4, null);

        ReviewException again = assertThrows(ReviewException.class, () -> reviewService.review(rental, 3, null));
        assertEquals("Hai già recensito questo noleggio", again.getMessage());
        assertEquals(2, reviews.count());
        assertEquals(1, reviewService.countOf(mario));
        assertEquals(1, reviewService.countOf(laura));
    }

    @Test
    @DisplayName("criterio 7: si guarda lo stato nel database, non quello della copia sullo schermo")
    void statusReadFromTheDatabase() {
        Booking inDatabase = bookings.save(confirmed(laura, 1));
        // The screen holds a copy that says «Conclusa», the database still says «Confermata».
        Booking onScreen = bookings.findById(inDatabase.getId()).orElseThrow();
        ReflectionTestUtils.setField(onScreen, "status", BookingStatus.COMPLETED);
        auth.signIn(laura);

        ReviewException error = assertThrows(ReviewException.class, () -> reviewService.review(onScreen, 5, null));

        assertEquals("Puoi recensire solo un noleggio concluso", error.getMessage());
        assertEquals(0, reviews.count());
    }

    @Test
    @DisplayName("criterio 4: voto mancante, nulla viene salvato")
    void noRatingSavesNothing() {
        Booking rental = completed(laura);
        auth.signIn(laura);

        assertThrows(ReviewException.class, () -> reviewService.review(rental, null, "Bene"));
        assertEquals(0, reviews.count());
    }

    @Test
    @DisplayName("criteri 8 e 9: media a un decimale, conteggio ed elenco dalla più recente")
    void averageAndList() throws ReviewException {
        assertEquals("Nessuna recensione", reviewService.ratingLineOf(mario));
        assertTrue(reviewService.reviewsOf(mario).isEmpty());

        auth.signIn(laura);
        Review first = reviewService.review(completed(laura), 5, null);
        auth.signIn(anna);
        Review second = reviewService.review(completed(anna), 4, "Puntuale");
        Review third = reviewService.review(completed(anna), 4, null);

        // (5 + 4 + 4) / 3 = 4.333... → 4,3
        assertEquals(new BigDecimal("4.3"), reviewService.averageOf(mario).orElseThrow());
        assertEquals("4,3 ★ (3 recensioni)", reviewService.ratingLineOf(mario));
        List<Long> ids = reviewService.reviewsOf(mario).stream().map(Review::getId).toList();
        assertEquals(List.of(third.getId(), second.getId(), first.getId()), ids);
    }

    @Test
    @DisplayName("canReview: attivo per le due parti di un noleggio concluso, non per un estraneo")
    void canReview() {
        Booking rental = completed(laura);

        auth.signIn(laura);
        assertTrue(reviewService.canReview(rental));
        auth.signIn(mario);
        assertTrue(reviewService.canReview(rental));
        auth.signIn(anna);
        assertFalse(reviewService.canReview(rental));
    }

    /** A booking of the drill, confirmed, from {@code daysAgo} days ago for 3 days. */
    private Booking confirmed(User renter, int daysAgo) {
        LocalDate start = LocalDate.now().minusDays(daysAgo);
        Booking booking = new Booking(drill, renter, start, start.plusDays(2));
        booking.confirm();
        return booking;
    }

    /** A concluded rental of the drill, saved: confirmed, then COMPLETED. */
    private Booking completed(User renter) {
        Booking booking = confirmed(renter, 20);
        booking.complete();
        return bookings.save(booking);
    }
}
