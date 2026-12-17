package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The agreed price when the owner accepts a request (Taiga task #200, user
 * story #154, criteria 3, 4, 6, 7 and 9): {@link BookingService#accept(Booking, BigDecimal)}
 * and {@link BookingService#acceptSummary(Booking, BigDecimal)}.
 *
 * <p>On H2, as {@link BookingAcceptRejectH2Test}: the «finished when» of the
 * task speaks of the total <em>saved</em>, so every check reads the booking
 * again from the database with {@link #reload(Booking)}. The transaction of
 * the test is switched off, so what the service commits is really saved, and
 * {@link #cleanUp()} deletes it by hand.
 *
 * <p>The messages are literal strings, the exact words of the criteria.
 */
@DataJpaTest
@Import({ BookingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#200 BookingService.accept con prezzo concordato (storia #154)")
class BookingAgreedPriceH2Test {

    // Messages of the criteria of user story #154, copied word by word.
    private static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";
    private static final String PRICE_ABOVE_REQUEST = "Il prezzo concordato non può superare quello della richiesta";
    private static final String AMOUNT_NOT_VALID = "Inserisci un importo in euro, per esempio 12,50";

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private BookingService bookingService;

    @Autowired
    private AuthService auth;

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

    private LocalDate today;
    private User mario;
    private User luigi;

    /** Mario's drill: 8.50 euro per day, deposit 20. */
    private Item drill;

    @BeforeEach
    void setUp() {
        today = LocalDate.now();
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        luigi = users.save(new User("Luigi", "Verdi", "luigi@example.com", HASH, cassino));
        drill = items.save(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20.00"), mario, diy,
                cassino));

        // The owner is logged in: he accepts the requests.
        auth.signIn(mario);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        bookings.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("finito quando: prezzo più basso → totale salvato = prezzo concordato × giorni, cauzione invariata (criteri 6 e 7)")
    void lowerPriceSavesNewTotalAndSameDeposit() throws BookingException {
        // From today + 2 to today + 4: 3 days, 25.50 at the price of the request.
        Booking request = pending(2, 4);

        bookingService.accept(request, new BigDecimal("6.00"));

        Booking saved = reload(request);
        assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
        assertEquals(0, new BigDecimal("6.00").compareTo(saved.getPricePerDay()));
        assertEquals(0, new BigDecimal("18.00").compareTo(saved.getTotal()));
        assertEquals(0, new BigDecimal("20.00").compareTo(saved.getDeposit()));
    }

    @Test
    @DisplayName("prezzo uguale a quello della richiesta: confermata con il totale di prima")
    void samePriceKeepsTotal() throws BookingException {
        Booking request = pending(2, 4);

        bookingService.accept(request, new BigDecimal("8.50"));

        Booking saved = reload(request);
        assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
        assertEquals(0, new BigDecimal("25.50").compareTo(saved.getTotal()));
    }

    @Test
    @DisplayName("accept(booking) senza prezzo funziona come prima: prezzo della richiesta")
    void acceptWithoutPriceUsesPriceOfRequest() throws BookingException {
        Booking request = pending(2, 4);

        bookingService.accept(request);

        Booking saved = reload(request);
        assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
        assertEquals(0, new BigDecimal("8.50").compareTo(saved.getPricePerDay()));
        assertEquals(0, new BigDecimal("25.50").compareTo(saved.getTotal()));
    }

    @ParameterizedTest(name = "prezzo {0} → «Il prezzo deve essere maggiore di 0»")
    @ValueSource(strings = { "0", "0.00", "-5" })
    @DisplayName("criterio 3: prezzo uguale o inferiore a 0, la richiesta resta com'era")
    void zeroOrNegativeRefused(String price) {
        Booking request = pending(2, 4);

        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.accept(request, new BigDecimal(price)));

        assertEquals(PRICE_NOT_POSITIVE, error.getMessage());
        assertUnchanged(request);
    }

    @Test
    @DisplayName("criterio 4: prezzo superiore a quello della richiesta, la richiesta resta com'era")
    void abovePriceOfRequestRefused() {
        Booking request = pending(2, 4);

        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.accept(request, new BigDecimal("8.51")));

        assertEquals(PRICE_ABOVE_REQUEST, error.getMessage());
        assertUnchanged(request);
    }

    @Test
    @DisplayName("vale il prezzo della richiesta, non quello attuale dell'annuncio")
    void limitIsPriceOfRequestNotOfItem() {
        Booking request = pending(2, 4);
        // The owner raises the price of the listing after the request.
        drill.update("Trapano", null, new BigDecimal("12.00"), new BigDecimal("20.00"), drill.getCategory(),
                drill.getCity());
        items.saveAndFlush(drill);

        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.accept(request, new BigDecimal("10.00")));

        assertEquals(PRICE_ABOVE_REQUEST, error.getMessage());
        assertUnchanged(request);
    }

    @Test
    @DisplayName("più di due decimali o prezzo mancante: «Inserisci un importo in euro, per esempio 12,50»")
    void badlyWrittenAmountRefused() {
        Booking request = pending(2, 4);

        BookingException tooManyDecimals = assertThrows(BookingException.class,
                () -> bookingService.accept(request, new BigDecimal("6.005")));
        BookingException missing = assertThrows(BookingException.class,
                () -> bookingService.accept(request, null));

        assertEquals(AMOUNT_NOT_VALID, tooManyDecimals.getMessage());
        assertEquals(AMOUNT_NOT_VALID, missing.getMessage());
        assertUnchanged(request);
    }

    @Test
    @DisplayName("criterio 9: rifiutata per un altro motivo («Date già prenotate») → prezzo, totale e stato invariati")
    void refusedForOverlapKeepsEverything() {
        Booking other = new Booking(drill, luigi, today.plusDays(3), today.plusDays(5));
        other.confirm();
        bookings.saveAndFlush(other);
        Booking request = pending(2, 4);

        assertThrows(BookingException.class, () -> bookingService.accept(request, new BigDecimal("6.00")));

        assertUnchanged(request);
    }

    @Test
    @DisplayName("riepilogo della finestra: giorni, prezzo concordato, totale noleggio, cauzione, totale da pagare")
    void summaryWithAgreedPrice() throws BookingException {
        Booking request = pending(2, 4);

        BookingSummary summary = bookingService.acceptSummary(request, new BigDecimal("6.00"));

        assertEquals(3, summary.days());
        assertEquals(new BigDecimal("6.00"), summary.pricePerDay());
        assertEquals(0, new BigDecimal("18.00").compareTo(summary.rentalTotal()));
        assertEquals(0, new BigDecimal("20.00").compareTo(summary.deposit()));
        assertEquals(0, new BigDecimal("38.00").compareTo(summary.totalToPay()));
        // The summary saves nothing.
        assertUnchanged(request);
    }

    @Test
    @DisplayName("riepilogo con un prezzo sbagliato: stesso messaggio del criterio")
    void summaryWithWrongPrice() {
        Booking request = pending(2, 4);

        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.acceptSummary(request, new BigDecimal("9")));

        assertEquals(PRICE_ABOVE_REQUEST, error.getMessage());
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    /** Saves a PENDING request of Luigi for the drill, from today + from to today + to. */
    private Booking pending(int from, int to) {
        return bookings.saveAndFlush(new Booking(drill, luigi, today.plusDays(from), today.plusDays(to)));
    }

    /** The booking as it is now in the database, not the object held by the test. */
    private Booking reload(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow();
    }

    /** Still «In attesa», with the price and the total of the request (3 days at 8.50). */
    private void assertUnchanged(Booking request) {
        Booking saved = reload(request);
        assertEquals(BookingStatus.PENDING, saved.getStatus());
        assertEquals(0, new BigDecimal("8.50").compareTo(saved.getPricePerDay()));
        assertEquals(0, new BigDecimal("25.50").compareTo(saved.getTotal()));
        assertEquals(0, new BigDecimal("20.00").compareTo(saved.getDeposit()));
    }
}
