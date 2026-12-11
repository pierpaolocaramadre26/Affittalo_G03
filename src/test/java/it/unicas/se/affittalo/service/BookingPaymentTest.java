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
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * Tests of the simulated payment (Taiga task #194, user story #164), that is
 * of {@link BookingService#pay(Booking)} and {@link BookingService#canPay(Booking)}
 * written in task #193.
 *
 * <p>The cases are the ones listed in the task:
 * <ul>
 *   <li>a CONFIRMED booking not yet paid becomes paid, with the date of the
 *       payment in {@code paidAt};</li>
 *   <li>a second payment of the same booking is an error;</li>
 *   <li>PENDING, REJECTED and COMPLETED bookings cannot be paid;</li>
 *   <li>a user who is not the renter gets «Puoi pagare solo i tuoi noleggi»
 *       (criterion 7);</li>
 *   <li>if the save fails, {@code paidAt} stays empty (criterion 4).</li>
 * </ul>
 *
 * <p>Why mocks and not H2: the rules under test are in the service and in
 * {@link Booking#pay()}, not in a query, and a failing save is easy to
 * simulate with a mock repository while it would be hard to provoke on a
 * real database. The transaction manager is a mock too, as in
 * {@link BookingServiceTest}: the TransactionTemplate simply runs the code.
 */
@DisplayName("BookingService: simulated payment")
class BookingPaymentTest {

    private BookingRepository bookings;
    private AuthService auth;
    private BookingService service;

    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() {
        bookings = mock(BookingRepository.class);
        auth = mock(AuthService.class);
        // Items and availabilities are not used by the payment, so plain mocks
        // with no behaviour are enough.
        service = new BookingService(bookings, mock(ItemRepository.class), mock(AvailabilityRepository.class),
                auth, mock(PlatformTransactionManager.class));

        // Mario owns the drill, Laura rents it. The ids are set by hand
        // because the service compares users by id, and without a database
        // nobody would assign them.
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        drill = new Item("Trapano", null, new BigDecimal("5"), new BigDecimal("30"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        // By default Laura, the renter, is logged in, and the save returns
        // the booking it receives, as Spring Data does.
        when(auth.currentUser()).thenReturn(Optional.of(laura));
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("a confirmed booking not yet paid becomes paid, with the date of the payment")
    void confirmedBookingIsPaid() throws BookingException {
        Booking onScreen = bookingIn(BookingStatus.CONFIRMED);
        Booking inDatabase = storedCopyOf(onScreen);
        assertTrue(service.canPay(onScreen), "«Paga» must be active before the payment (criterion 1)");

        LocalDateTime before = LocalDateTime.now();
        Booking paid = service.pay(onScreen);
        LocalDateTime after = LocalDateTime.now();

        // The service pays the copy read again from the database and saves it.
        assertTrue(paid.isPaid());
        assertNotNull(paid.getPaidAt());
        // paidAt is the moment of the payment: not before the call, not after it.
        assertFalse(paid.getPaidAt().isBefore(before));
        assertFalse(paid.getPaidAt().isAfter(after));
        assertEquals(BookingStatus.CONFIRMED, paid.getStatus(), "paying does not change the status");
        verify(bookings).saveAndFlush(inDatabase);
        assertFalse(service.canPay(paid), "«Paga» must not be active after the payment (criterion 5)");
    }

    @Test
    @DisplayName("a second payment of the same booking is refused and the first date is kept")
    void secondPaymentRefused() throws BookingException {
        Booking onScreen = bookingIn(BookingStatus.CONFIRMED);
        storedCopyOf(onScreen);
        LocalDateTime firstPayment = service.pay(onScreen).getPaidAt();

        // The screen may still show the old, unpaid row: the service reads the
        // booking again from the database, finds it paid and refuses.
        assertThrows(IllegalStateException.class, () -> service.pay(onScreen));

        Booking inDatabase = bookings.findById(onScreen.getId()).orElseThrow();
        assertEquals(firstPayment, inDatabase.getPaidAt(), "the date of the first payment must not change");
        verify(bookings, times(1)).saveAndFlush(any());
    }

    // One run for each status that cannot be paid. CANCELLED and IN_PROGRESS
    // are left out on purpose: the task lists only these three, and
    // IN_PROGRESS is not used by the application (Sprint 3 decision).
    @ParameterizedTest(name = "{0}")
    @EnumSource(value = BookingStatus.class, names = { "PENDING", "REJECTED", "COMPLETED" })
    @DisplayName("a booking that is not confirmed cannot be paid")
    void notConfirmedRefused(BookingStatus status) {
        Booking onScreen = bookingIn(status);
        storedCopyOf(onScreen);

        assertFalse(service.canPay(onScreen), "«Paga» must not be active (criterion 1)");
        assertThrows(IllegalStateException.class, () -> service.pay(onScreen));
        assertNull(bookings.findById(onScreen.getId()).orElseThrow().getPaidAt());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a user who is not the renter gets «Puoi pagare solo i tuoi noleggi»")
    void onlyTheRenterCanPay() {
        Booking onScreen = bookingIn(BookingStatus.CONFIRMED);
        storedCopyOf(onScreen);
        // Mario is the owner of the item, not the renter of the booking.
        when(auth.currentUser()).thenReturn(Optional.of(mario));

        BookingException error = assertThrows(BookingException.class, () -> service.pay(onScreen));

        assertEquals("Puoi pagare solo i tuoi noleggi", error.getMessage());
        assertFalse(service.canPay(onScreen));
        assertNull(onScreen.getPaidAt());
        // The check comes before any access to the database.
        verify(bookings, never()).findById(any());
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("if the save fails the booking stays to be paid, with paidAt empty")
    void failedSaveLeavesBookingUnpaid() {
        Booking onScreen = bookingIn(BookingStatus.CONFIRMED);
        storedCopyOf(onScreen);
        // The database stops answering at the moment of the save.
        when(bookings.saveAndFlush(any(Booking.class)))
                .thenThrow(new DataAccessResourceFailureException("database down"));

        assertThrows(DatabaseUnavailableException.class, () -> service.pay(onScreen));

        // The object shown on the screen is never touched by the service:
        // the row stays «to be paid» and «Paga» stays active (criterion 4).
        assertNull(onScreen.getPaidAt());
        assertFalse(onScreen.isPaid());
        assertTrue(service.canPay(onScreen));
    }

    /**
     * A booking of the drill by Laura, with id 100, in the given status.
     *
     * <p>A new Booking is always PENDING; CONFIRMED is reached with
     * {@link Booking#confirm()}, as in the application. REJECTED and
     * COMPLETED have no method yet (they arrive with other user stories),
     * so the field is set directly.
     */
    private Booking bookingIn(BookingStatus status) {
        LocalDate start = LocalDate.now().plusDays(1);
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", 100L);
        if (status == BookingStatus.CONFIRMED) {
            booking.confirm();
        } else if (status != BookingStatus.PENDING) {
            ReflectionTestUtils.setField(booking, "status", status);
        }
        return booking;
    }

    /**
     * Puts in the mock repository a separate copy of the booking, which plays
     * the row in the database.
     *
     * <p>Why a copy: with JPA, findById returns an object different from the
     * one the screen holds, so a change made by the service is not seen by the
     * screen until the save succeeds. Returning the same object would hide
     * the case of the failed save.
     */
    private Booking storedCopyOf(Booking onScreen) {
        Booking copy = bookingIn(onScreen.getStatus());
        when(bookings.findById(onScreen.getId())).thenReturn(Optional.of(copy));
        return copy;
    }
}
