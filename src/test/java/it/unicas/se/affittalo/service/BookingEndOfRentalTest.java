package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
 * Tests of the double confirmation of the end of a rental (Taiga task #204,
 * user story #155), that is of {@link BookingService#confirmEnd(Booking)} and
 * {@link BookingService#canConfirmEnd(Booking)} written in task #203.
 *
 * <p>The cases are the ones listed in the task:
 * <ul>
 *   <li>only the owner confirms: the booking stays CONFIRMED with
 *       {@code ownerConfirmedEnd}; then the renter confirms and it becomes
 *       COMPLETED; the same in the opposite order;</li>
 *   <li>a CONFIRMED booking that has not started yet is refused;</li>
 *   <li>PENDING, REJECTED and COMPLETED bookings are refused;</li>
 *   <li>a third user gets «Puoi confermare solo i tuoi noleggi»;</li>
 *   <li>a second confirmation of the same side is an error;</li>
 *   <li>if the save fails nothing changes;</li>
 *   <li>a booking not paid yet gets «Il noleggio non è stato ancora pagato»;</li>
 *   <li>a paid booking, once concluded, has the date in
 *       {@code depositReturnedAt}.</li>
 * </ul>
 * The automatic conclusion after 14 days is tested on H2 in
 * {@link CompleteOverdueH2Test}, because there the rule is in a query.
 *
 * <p>Why mocks and not H2, as in {@link BookingPaymentTest}: the rules under
 * test are in the service and in the entity, not in a query, and a failing
 * save is easy to simulate with a mock repository while it would be hard to
 * provoke on a real database. The transaction manager is a mock too: the
 * TransactionTemplate simply runs the code.
 *
 * <p>The clock of the service is fixed on {@link #TODAY}, so "the rental has
 * started" always means the same thing, whatever day the test is run.
 *
 * <p>The messages are literal strings, the exact words of the criteria: a
 * change to the text in the service would make the test fail.
 */
@DisplayName("BookingService: double confirmation of the end of the rental")
class BookingEndOfRentalTest {

    /** The day the service believes it is. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    // Messages of the criteria of user story #155, copied word by word.
    private static final String NOT_YOUR_RENTAL = "Puoi confermare solo i tuoi noleggi";
    private static final String NOT_PAID = "Il noleggio non è stato ancora pagato";

    private BookingRepository bookings;
    private AuthService auth;
    private BookingService service;

    /** The owner of the drill. */
    private User mario;

    /** The renter of the drill. */
    private User laura;

    /** A third user, neither owner nor renter. */
    private User giulia;

    private Item drill;

    @BeforeEach
    void setUp() {
        bookings = mock(BookingRepository.class);
        auth = mock(AuthService.class);
        // The package-private constructor accepts a clock: here a fixed one.
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        // Items and availabilities are not used by the end of the rental, so
        // plain mocks with no behaviour are enough.
        service = new BookingService(bookings, mock(ItemRepository.class), mock(AvailabilityRepository.class),
                auth, mock(PlatformTransactionManager.class), clock);

        // Mario owns the drill, Laura rents it, Giulia has nothing to do with
        // it. The ids are set by hand because the service compares users by
        // id, and without a database nobody would assign them.
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        giulia = new User("Giulia", "Verdi", "giulia@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        ReflectionTestUtils.setField(giulia, "id", 3L);
        drill = new Item("Trapano", null, new BigDecimal("5"), new BigDecimal("30"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        // The save returns the booking it receives, as Spring Data does.
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("owner first: the booking stays confirmed, then with the renter it is concluded")
    void ownerThenRenter() throws BookingException {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        storedCopyOf(onScreen);

        // 1. Mario, the owner, confirms that the drill came back.
        logIn(mario);
        assertTrue(service.canConfirmEnd(onScreen), "«Oggetto restituito» must be active (criterion 1)");
        Booking afterOwner = service.confirmEnd(onScreen);

        // One confirmation is not enough (criterion 5).
        assertEquals(BookingStatus.CONFIRMED, afterOwner.getStatus());
        assertTrue(afterOwner.isOwnerConfirmedEnd());
        assertFalse(afterOwner.isRenterConfirmedEnd());
        assertNull(afterOwner.getDepositReturnedAt(), "the money is not settled until the rental is concluded");
        assertFalse(service.canConfirmEnd(afterOwner), "the owner's button must be disabled now (criterion 5)");

        // 2. Laura, the renter, confirms that everything went well.
        logIn(laura);
        assertTrue(service.canConfirmEnd(afterOwner), "«Noleggio senza problemi» must still be active");
        Booking afterRenter = service.confirmEnd(onScreen);

        // With both confirmations the rental is concluded (criterion 6).
        assertEquals(BookingStatus.COMPLETED, afterRenter.getStatus());
        assertTrue(afterRenter.isOwnerConfirmedEnd());
        assertTrue(afterRenter.isRenterConfirmedEnd());
        assertNotNull(afterRenter.getDepositReturnedAt(), "a paid booking gets the date (criterion 12)");
        verify(bookings, times(2)).saveAndFlush(any());
    }

    @Test
    @DisplayName("renter first: the booking stays confirmed, then with the owner it is concluded")
    void renterThenOwner() throws BookingException {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        storedCopyOf(onScreen);

        // 1. Laura, the renter, confirms first this time.
        logIn(laura);
        Booking afterRenter = service.confirmEnd(onScreen);

        assertEquals(BookingStatus.CONFIRMED, afterRenter.getStatus());
        assertTrue(afterRenter.isRenterConfirmedEnd());
        assertFalse(afterRenter.isOwnerConfirmedEnd());
        assertFalse(service.canConfirmEnd(afterRenter), "the renter's button must be disabled now (criterion 5)");

        // 2. Mario, the owner, confirms second.
        logIn(mario);
        Booking afterOwner = service.confirmEnd(onScreen);

        // The order of the two confirmations does not matter (criterion 6).
        assertEquals(BookingStatus.COMPLETED, afterOwner.getStatus());
        assertTrue(afterOwner.isOwnerConfirmedEnd());
        assertTrue(afterOwner.isRenterConfirmedEnd());
    }

    @Test
    @DisplayName("a rental that starts today can already be confirmed")
    void rentalStartingTodayAllowed() throws BookingException {
        // Limit of criteria 1 and 2: «data di inizio uguale o precedente a oggi».
        Booking onScreen = paidRentalStartingOn(TODAY);
        storedCopyOf(onScreen);
        logIn(mario);

        assertTrue(service.canConfirmEnd(onScreen));
        Booking saved = service.confirmEnd(onScreen);

        assertTrue(saved.isOwnerConfirmedEnd());
    }

    @Test
    @DisplayName("a confirmed booking that has not started yet is refused")
    void futureRentalRefused() {
        // Paid and confirmed, but it starts tomorrow.
        Booking onScreen = paidRentalStartingOn(TODAY.plusDays(1));
        Booking inDatabase = storedCopyOf(onScreen);

        // Neither side can confirm (criteria 1 and 2).
        logIn(mario);
        assertFalse(service.canConfirmEnd(onScreen), "«Oggetto restituito» must not be active");
        assertThrows(IllegalStateException.class, () -> service.confirmEnd(onScreen));
        logIn(laura);
        assertFalse(service.canConfirmEnd(onScreen), "«Noleggio senza problemi» must not be active");
        assertThrows(IllegalStateException.class, () -> service.confirmEnd(onScreen));

        // Nothing was recorded and nothing was saved.
        assertFalse(inDatabase.isOwnerConfirmedEnd());
        assertFalse(inDatabase.isRenterConfirmedEnd());
        verify(bookings, never()).saveAndFlush(any());
    }

    // One run for each status the task lists. CANCELLED and IN_PROGRESS are
    // left out on purpose: IN_PROGRESS is not used by the application
    // (Sprint 3 decision) and no screen cancels a booking.
    @ParameterizedTest(name = "{0}")
    @EnumSource(value = BookingStatus.class, names = { "PENDING", "REJECTED", "COMPLETED" })
    @DisplayName("a booking that is not confirmed is refused")
    void notConfirmedRefused(BookingStatus status) {
        Booking onScreen = paidBookingIn(status);
        Booking inDatabase = storedCopyOf(onScreen);
        logIn(mario);

        assertFalse(service.canConfirmEnd(onScreen), "the buttons must not be active (criteria 1 and 2)");
        assertThrows(IllegalStateException.class, () -> service.confirmEnd(onScreen));

        // The status does not change and nothing is saved.
        assertEquals(status, inDatabase.getStatus());
        assertFalse(inDatabase.isOwnerConfirmedEnd());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a third user gets «Puoi confermare solo i tuoi noleggi»")
    void thirdUserRefused() {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        Booking inDatabase = storedCopyOf(onScreen);
        // Giulia is neither the owner of the drill nor its renter.
        logIn(giulia);

        assertFalse(service.canConfirmEnd(onScreen));
        BookingException error = assertThrows(BookingException.class, () -> service.confirmEnd(onScreen));

        assertEquals(NOT_YOUR_RENTAL, error.getMessage());
        assertFalse(inDatabase.isOwnerConfirmedEnd());
        assertFalse(inDatabase.isRenterConfirmedEnd());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a second confirmation of the same side is an error")
    void secondConfirmationOfSameSideRefused() throws BookingException {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        Booking inDatabase = storedCopyOf(onScreen);
        logIn(mario);
        service.confirmEnd(onScreen);

        // The screen may still show the old row, not confirmed: the service
        // reads the booking again from the database, finds the owner's
        // confirmation already there and refuses.
        assertThrows(IllegalStateException.class, () -> service.confirmEnd(onScreen));

        // A second confirmation of the owner does not replace the renter's:
        // the booking is still waiting for Laura.
        assertEquals(BookingStatus.CONFIRMED, inDatabase.getStatus());
        assertFalse(inDatabase.isRenterConfirmedEnd());
        verify(bookings, times(1)).saveAndFlush(any());
    }

    @Test
    @DisplayName("if the save fails nothing changes on the screen")
    void failedSaveChangesNothing() {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        storedCopyOf(onScreen);
        logIn(mario);
        // The database stops answering at the moment of the save.
        when(bookings.saveAndFlush(any(Booking.class)))
                .thenThrow(new DataAccessResourceFailureException("database down"));

        assertThrows(DatabaseUnavailableException.class, () -> service.confirmEnd(onScreen));

        // The object shown on the screen is never touched by the service: the
        // row is still «Confermata» with no confirmation, and the button stays
        // active so the owner can try again (criterion 8). In the real
        // database the transaction is rolled back, so the row does not change
        // either.
        assertEquals(BookingStatus.CONFIRMED, onScreen.getStatus());
        assertFalse(onScreen.isOwnerConfirmedEnd());
        assertTrue(service.canConfirmEnd(onScreen));
    }

    @Test
    @DisplayName("a booking not paid yet gets «Il noleggio non è stato ancora pagato»")
    void notPaidRefused() {
        // Confirmed and started, but Laura never pressed «Paga».
        Booking onScreen = rentalStartingOn(TODAY.minusDays(3));
        Booking inDatabase = storedCopyOf(onScreen);

        // The same answer for both sides (criterion 11).
        logIn(mario);
        assertFalse(service.canConfirmEnd(onScreen), "«Oggetto restituito» must be disabled");
        BookingException toOwner = assertThrows(BookingException.class, () -> service.confirmEnd(onScreen));
        logIn(laura);
        assertFalse(service.canConfirmEnd(onScreen), "«Noleggio senza problemi» must be disabled");
        BookingException toRenter = assertThrows(BookingException.class, () -> service.confirmEnd(onScreen));

        assertEquals(NOT_PAID, toOwner.getMessage());
        assertEquals(NOT_PAID, toRenter.getMessage());
        assertFalse(inDatabase.isOwnerConfirmedEnd());
        assertFalse(inDatabase.isRenterConfirmedEnd());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a paid booking, once concluded, has the date in depositReturnedAt")
    void concludedPaidBookingHasDepositReturnedAt() throws BookingException {
        Booking onScreen = paidRentalStartingOn(TODAY.minusDays(3));
        storedCopyOf(onScreen);
        logIn(mario);
        service.confirmEnd(onScreen);
        logIn(laura);

        LocalDateTime before = LocalDateTime.now();
        Booking concluded = service.confirmEnd(onScreen);
        LocalDateTime after = LocalDateTime.now();

        // Criterion 12: the deposit goes back to the renter and the amount to
        // the owner at the moment of the conclusion, not before, not after.
        assertEquals(BookingStatus.COMPLETED, concluded.getStatus());
        assertNotNull(concluded.getDepositReturnedAt());
        assertFalse(concluded.getDepositReturnedAt().isBefore(before));
        assertFalse(concluded.getDepositReturnedAt().isAfter(after));
        // The payment date is not touched by the conclusion.
        assertTrue(concluded.isPaid());
    }

    /** Makes the given user the logged-in one. */
    private void logIn(User user) {
        when(auth.currentUser()).thenReturn(Optional.of(user));
    }

    /**
     * A booking of the drill by Laura, with id 100, three days long,
     * confirmed by Mario but not paid.
     *
     * <p>A new Booking is always PENDING; CONFIRMED is reached with
     * {@link Booking#confirm()}, as in the application.
     */
    private Booking rentalStartingOn(LocalDate start) {
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", 100L);
        booking.confirm();
        return booking;
    }

    /** As {@link #rentalStartingOn}, and paid by Laura with {@link Booking#pay()}. */
    private Booking paidRentalStartingOn(LocalDate start) {
        Booking booking = rentalStartingOn(start);
        booking.pay();
        return booking;
    }

    /**
     * A booking of the drill by Laura, already started, in the given status
     * and with a payment date.
     *
     * <p>The status and the payment date are set directly: a PENDING or
     * REJECTED booking cannot be paid with {@link Booking#pay()}. Giving all
     * of them a payment date means that the only reason for the refusal is
     * the status, and not the missing payment, which has its own test.
     */
    private Booking paidBookingIn(BookingStatus status) {
        LocalDate start = TODAY.minusDays(3);
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", 100L);
        ReflectionTestUtils.setField(booking, "status", status);
        ReflectionTestUtils.setField(booking, "paidAt", LocalDateTime.now().minusDays(5));
        return booking;
    }

    /**
     * Puts in the mock repository a separate copy of the booking, which plays
     * the row in the database: same id, status, dates and payment date.
     *
     * <p>Why a copy: with JPA, findById returns an object different from the
     * one the screen holds, so a change made by the service is not seen by
     * the screen until the save succeeds. Returning the same object would
     * hide the case of the failed save. The same copy is returned at every
     * call, so a confirmation saved by one side is found by the other.
     */
    private Booking storedCopyOf(Booking onScreen) {
        Booking copy = new Booking(drill, laura, onScreen.getStartDate(), onScreen.getEndDate());
        ReflectionTestUtils.setField(copy, "id", onScreen.getId());
        ReflectionTestUtils.setField(copy, "status", onScreen.getStatus());
        ReflectionTestUtils.setField(copy, "paidAt", onScreen.getPaidAt());
        when(bookings.findById(onScreen.getId())).thenReturn(Optional.of(copy));
        return copy;
    }
}
