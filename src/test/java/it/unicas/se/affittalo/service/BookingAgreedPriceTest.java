package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * Tests of the agreed price (Taiga task #201, user story #154), that is of
 * {@link BookingService#accept(Booking, BigDecimal)} written in task #200.
 *
 * <p>The cases are the ones listed in the task:
 * <ul>
 *   <li>a lower agreed price → the total is computed again, the deposit does
 *       not change (criteria 6 and 7);</li>
 *   <li>the same price as the request → allowed;</li>
 *   <li>a higher price → «Il prezzo concordato non può superare quello della
 *       richiesta» (criterion 4);</li>
 *   <li>0 or a negative price → «Il prezzo deve essere maggiore di 0»
 *       (criterion 3);</li>
 *   <li>the save fails → the request is still PENDING with the old price
 *       (criterion 9).</li>
 * </ul>
 *
 * <p>Built like {@link BookingPaymentTest}: mock repositories and a mock
 * transaction manager, so the TransactionTemplate simply runs the code, and
 * findById returns a separate copy of the booking, as JPA does. The H2 tests
 * of task #200 ({@code BookingAgreedPriceH2Test}) check the same rules on a
 * real database; these check them without one, and make the failed save easy
 * to provoke.
 *
 * <p>The request: Laura rents Mario's drill for 3 days at 5,00 € a day, with
 * 30,00 € of deposit, so 15,00 € of rental. Mario, the owner, is logged in.
 */
@DisplayName("BookingService: agreed price when accepting (task #201)")
class BookingAgreedPriceTest {

    private static final BigDecimal REQUESTED_PRICE = new BigDecimal("5.00");
    private static final BigDecimal DEPOSIT = new BigDecimal("30.00");

    private BookingRepository bookings;
    private BookingService service;

    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() {
        bookings = mock(BookingRepository.class);
        AuthService auth = mock(AuthService.class);
        // Items and availabilities are not used when accepting: plain mocks are enough.
        service = new BookingService(bookings, mock(ItemRepository.class), mock(AvailabilityRepository.class),
                auth, mock(PlatformTransactionManager.class));

        // The ids are set by hand: the service compares users by id, and
        // without a database nobody would assign them.
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        drill = new Item("Trapano", null, REQUESTED_PRICE, DEPOSIT, mario, new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        // Mario, the owner, accepts; the save returns the booking it receives,
        // as Spring Data does. existsOverlapping and findPendingOverlapping
        // keep the defaults of Mockito: no confirmed booking, no other request.
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        when(bookings.save(any(Booking.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("a lower price: the total is agreed price × days, the deposit does not change")
    void lowerPrice() throws BookingException {
        Booking onScreen = request();
        Booking inDatabase = storedCopyOf(onScreen);

        Booking accepted = service.accept(onScreen, new BigDecimal("3.50"));

        // The service confirms and saves the copy read again from the database.
        assertSame(inDatabase, accepted);
        verify(bookings).save(inDatabase);
        assertEquals(BookingStatus.CONFIRMED, accepted.getStatus());
        assertAmount("3.50", accepted.getPricePerDay());
        assertAmount("10.50", accepted.getTotal());
        assertAmount("30.00", accepted.getDeposit());
    }

    @Test
    @DisplayName("the same price as the request is allowed: confirmed with the total of the request")
    void samePrice() throws BookingException {
        Booking onScreen = request();
        storedCopyOf(onScreen);

        Booking accepted = service.accept(onScreen, new BigDecimal("5"));

        assertEquals(BookingStatus.CONFIRMED, accepted.getStatus());
        assertAmount("5.00", accepted.getPricePerDay());
        assertAmount("15.00", accepted.getTotal());
        assertAmount("30.00", accepted.getDeposit());
    }

    @Test
    @DisplayName("criterion 4: a higher price → «Il prezzo concordato non può superare quello della richiesta»")
    void higherPrice() {
        Booking onScreen = request();
        storedCopyOf(onScreen);

        BookingException error = assertThrows(BookingException.class,
                () -> service.accept(onScreen, new BigDecimal("5.01")));

        assertEquals("Il prezzo concordato non può superare quello della richiesta", error.getMessage());
        assertUnchanged(onScreen);
        // The price is checked before the transaction: the database is not even read.
        verify(bookings, never()).findById(any());
        verify(bookings, never()).save(any());
    }

    @ParameterizedTest(name = "agreed price {0}")
    @ValueSource(strings = {"0", "0.00", "-1", "-5.00"})
    @DisplayName("criterion 3: 0 or a negative price → «Il prezzo deve essere maggiore di 0»")
    void notPositive(String price) {
        Booking onScreen = request();
        storedCopyOf(onScreen);

        BookingException error = assertThrows(BookingException.class,
                () -> service.accept(onScreen, new BigDecimal(price)));

        assertEquals("Il prezzo deve essere maggiore di 0", error.getMessage());
        assertUnchanged(onScreen);
        verify(bookings, never()).findById(any());
        verify(bookings, never()).save(any());
    }

    @Test
    @DisplayName("criterion 9: the save fails → database error, the request is still PENDING with the old price")
    void saveFails() {
        Booking onScreen = request();
        storedCopyOf(onScreen);
        // The database stops answering at the moment of the save.
        when(bookings.save(any(Booking.class))).thenThrow(new DataAccessResourceFailureException("database down"));

        assertThrows(DatabaseUnavailableException.class, () -> service.accept(onScreen, new BigDecimal("3.50")));

        // The object shown on the screen is never touched by the service: the
        // row stays «In attesa» at 5,00 € a day and «Accetta» can be tried again.
        assertUnchanged(onScreen);
    }

    /** A PENDING request of Laura for Mario's drill, starting tomorrow, for 3 days. */
    private Booking request() {
        LocalDate start = LocalDate.now().plusDays(1);
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", 100L);
        return booking;
    }

    /**
     * Puts in the mock repository a separate copy of the request, which plays
     * the row in the database. With JPA, findById returns an object different
     * from the one the screen holds: returning the same object would hide the
     * case of the failed save.
     */
    private Booking storedCopyOf(Booking onScreen) {
        Booking copy = request();
        when(bookings.findById(onScreen.getId())).thenReturn(Optional.of(copy));
        return copy;
    }

    private static void assertUnchanged(Booking onScreen) {
        assertEquals(BookingStatus.PENDING, onScreen.getStatus());
        assertAmount("5.00", onScreen.getPricePerDay());
        assertAmount("15.00", onScreen.getTotal());
        assertAmount("30.00", onScreen.getDeposit());
    }

    /** Compares amounts by value: 15, 15.0 and 15.00 are the same amount. */
    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }
}
