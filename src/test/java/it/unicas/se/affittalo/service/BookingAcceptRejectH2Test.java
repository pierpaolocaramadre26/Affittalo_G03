package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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
 * The rules for accepting and rejecting a received request (Taiga task #175,
 * user story #151): {@link BookingService#accept(Booking)} and
 * {@link BookingService#reject(Booking)}.
 *
 * <p>The first group, {@link TaskCases}, holds exactly the cases listed by
 * task #175, in the same order, so they can be ticked one by one. The second
 * group, {@link Limits}, adds the limits that the criteria of the story ask
 * for: a refused request does not change, a rejected request ends REJECTED.
 *
 * <p>On H2 and not with mocks: which requests overlap a confirmed booking, and
 * which pending requests are rejected together with an acceptance, are decided
 * by the queries of BookingRepository, so a mock would prove nothing. As in
 * {@link BookingRulesH2Test}, the transaction of the test is switched off
 * ({@code NOT_SUPPORTED}): what the service commits is really in the database,
 * every check reads it again with {@link #statusOf(Booking)}, and
 * {@link #cleanUp()} deletes it by hand.
 *
 * <p>The requests are saved straight into the repository and not with
 * {@code request()}: so a test can also prepare a request whose start date has
 * already passed, which {@code request()} would refuse.
 *
 * <p>The messages are literal strings, the exact words of the criteria: a
 * change to the text in the service would make the test fail.
 */
@DataJpaTest
@Import({ BookingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#175 BookingService.accept/reject: accettare o rifiutare una richiesta (storia #151)")
class BookingAcceptRejectH2Test {

    // Messages of the criteria of user story #151, copied word by word.
    private static final String ALREADY_BOOKED = "Date già prenotate";
    private static final String ALREADY_STARTED = "Non puoi accettare un noleggio che doveva già iniziare";
    private static final String NOT_PENDING = "Questa richiesta non è più in attesa";
    private static final String NOT_YOUR_REQUEST = "Puoi gestire solo le richieste dei tuoi annunci";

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

    /** The owner of the drill: by default the logged-in user. */
    private User mario;

    /** Two renters, so that two requests can compete for the same days. */
    private User luigi;
    private User laura;

    /** Mario's listing, the one the requests are for. */
    private Item drill;

    @BeforeEach
    void setUp() {
        today = LocalDate.now();
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        luigi = users.save(new User("Luigi", "Verdi", "luigi@example.com", HASH, cassino));
        laura = users.save(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
        drill = items.save(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20"), mario, diy, cassino));

        // By default the owner is logged in: he is the one who accepts or rejects.
        auth.signIn(mario);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign keys.
        bookings.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    /** The cases of task #175, one test each, in the order of the task. */
    @Nested
    @DisplayName("I casi del task #175")
    class TaskCases {

        @Test
        @DisplayName("1. accetta una PENDING → CONFIRMED (criterio 3)")
        void acceptPendingConfirms() throws BookingException {
            Booking request = pending(luigi, 2, 4);

            Booking saved = bookingService.accept(request);

            // Both the returned object and the row in the database are CONFIRMED.
            assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
            assertEquals(BookingStatus.CONFIRMED, statusOf(request));
        }

        @Test
        @DisplayName("2. accetta con sovrapposizione → «Date già prenotate» (criterio 4)")
        void acceptOverlappingConfirmedRefused() {
            // Days 2-4 are already confirmed; the new request has day 4 in common.
            confirmed(laura, 2, 4);
            Booking request = pending(luigi, 4, 6);

            BookingException error = assertThrows(BookingException.class, () -> bookingService.accept(request));

            assertEquals(ALREADY_BOOKED, error.getMessage());
            // The request stays «In attesa», as criterion 4 asks.
            assertEquals(BookingStatus.PENDING, statusOf(request));
        }

        @Test
        @DisplayName("3. data di inizio passata → rifiutata (criterio 5)")
        void acceptStartInPastRefused() {
            // The rental should have started yesterday.
            Booking request = pending(luigi, -1, 3);

            BookingException error = assertThrows(BookingException.class, () -> bookingService.accept(request));

            assertEquals(ALREADY_STARTED, error.getMessage());
            assertEquals(BookingStatus.PENDING, statusOf(request));
        }

        @Test
        @DisplayName("4. le altre PENDING sovrapposte diventano REJECTED, quelle non sovrapposte no (criterio 6)")
        void acceptRejectsOnlyOverlappingPending() throws BookingException {
            Booking accepted = pending(luigi, 3, 5);
            Booking overlapping = pending(laura, 5, 7);   // day 5 in common
            Booking separate = pending(laura, 6, 8);      // no day in common

            bookingService.accept(accepted);

            assertEquals(BookingStatus.CONFIRMED, statusOf(accepted));
            assertEquals(BookingStatus.REJECTED, statusOf(overlapping));
            assertEquals(BookingStatus.PENDING, statusOf(separate));
        }

        @Test
        @DisplayName("5. reject di una non PENDING → errore")
        void rejectNotPendingRefused() {
            Booking request = confirmed(luigi, 2, 4);

            BookingException error = assertThrows(BookingException.class, () -> bookingService.reject(request));

            assertEquals(NOT_PENDING, error.getMessage());
            // A confirmed booking is not turned back to rejected.
            assertEquals(BookingStatus.CONFIRMED, statusOf(request));
        }

        @Test
        @DisplayName("6. utente che non è il proprietario → errore, sia per accetta sia per rifiuta")
        void notOwnerRefused() {
            Booking request = pending(luigi, 2, 4);
            // Laura is logged in, but the drill is Mario's.
            auth.signIn(laura);

            BookingException onAccept = assertThrows(BookingException.class, () -> bookingService.accept(request));
            BookingException onReject = assertThrows(BookingException.class, () -> bookingService.reject(request));

            assertEquals(NOT_YOUR_REQUEST, onAccept.getMessage());
            assertEquals(NOT_YOUR_REQUEST, onReject.getMessage());
            assertEquals(BookingStatus.PENDING, statusOf(request));
        }
    }

    /** Limits of the same rules, from the criteria of user story #151. */
    @Nested
    @DisplayName("Limiti")
    class Limits {

        @Test
        @DisplayName("rifiuta una PENDING → REJECTED (criterio 7)")
        void rejectPendingRejects() throws BookingException {
            Booking request = pending(luigi, 2, 4);

            Booking saved = bookingService.reject(request);

            assertEquals(BookingStatus.REJECTED, saved.getStatus());
            assertEquals(BookingStatus.REJECTED, statusOf(request));
        }

        @Test
        @DisplayName("rifiutare non tocca le altre richieste sovrapposte")
        void rejectLeavesOthersPending() throws BookingException {
            Booking rejected = pending(luigi, 2, 4);
            Booking other = pending(laura, 3, 5);

            bookingService.reject(rejected);

            // Only an acceptance rejects the others: a rejection frees the days.
            assertEquals(BookingStatus.PENDING, statusOf(other));
        }

        @Test
        @DisplayName("accettare una richiesta già accettata → errore (criterio 2)")
        void acceptTwiceRefused() throws BookingException {
            Booking request = pending(luigi, 2, 4);
            bookingService.accept(request);

            // The screen still holds the old copy, PENDING: the service reads the row again.
            BookingException error = assertThrows(BookingException.class, () -> bookingService.accept(request));

            assertEquals(NOT_PENDING, error.getMessage());
        }

        @Test
        @DisplayName("data di inizio oggi: si può ancora accettare")
        void acceptStartTodayAllowed() throws BookingException {
            Booking request = pending(luigi, 0, 2);

            bookingService.accept(request);

            assertEquals(BookingStatus.CONFIRMED, statusOf(request));
        }

        @Test
        @DisplayName("un solo giorno in comune con una confermata basta per «Date già prenotate»")
        void oneDayInCommonIsAnOverlap() {
            confirmed(laura, 5, 7);
            // Ends on day 5, the first day of the confirmed booking.
            Booking request = pending(luigi, 3, 5);

            BookingException error = assertThrows(BookingException.class, () -> bookingService.accept(request));

            assertEquals(ALREADY_BOOKED, error.getMessage());
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    /**
     * Saves a PENDING request of the renter for the drill, from today + from
     * to today + to (a negative number means a day in the past).
     */
    private Booking pending(User renter, int from, int to) {
        return bookings.saveAndFlush(new Booking(drill, renter, today.plusDays(from), today.plusDays(to)));
    }

    /** Saves a request already CONFIRMED, as if the owner had accepted it before. */
    private Booking confirmed(User renter, int from, int to) {
        Booking booking = new Booking(drill, renter, today.plusDays(from), today.plusDays(to));
        booking.confirm();
        return bookings.saveAndFlush(booking);
    }

    /** The status of the booking as it is now in the database, not in the object held by the test. */
    private BookingStatus statusOf(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow().getStatus();
    }
}
