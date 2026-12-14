package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.BookingException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

@DisplayName("BookingService: booking rules")
class BookingServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private BookingRepository bookings;
    private ItemRepository items;
    private AvailabilityRepository availabilities;
    private AuthService auth;
    private BookingService service;

    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() {
        bookings = mock(BookingRepository.class);
        items = mock(ItemRepository.class);
        availabilities = mock(AvailabilityRepository.class);
        auth = mock(AuthService.class);
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new BookingService(bookings, items, availabilities, auth,
                mock(PlatformTransactionManager.class), clock);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        drill = new Item("Trapano", null, new BigDecimal("5"), new BigDecimal("30"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        when(auth.currentUser()).thenReturn(Optional.of(laura));
        when(items.findById(10L)).thenReturn(Optional.of(drill));
        when(availabilities.findByItemIdOrderByStartDateAsc(10L))
                .thenReturn(List.of(new Availability(drill, TODAY, TODAY.plusDays(10))));
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Nested
    @DisplayName("a valid request")
    class ValidRequest {

        @Test
        @DisplayName("is saved as pending, with the renter and the item")
        void savedAsPending() throws BookingException {
            Booking booking = service.request(drill, TODAY.plusDays(1), TODAY.plusDays(3));

            assertSame(drill, booking.getItem());
            assertSame(laura, booking.getRenter());
            assertEquals(BookingStatus.PENDING, booking.getStatus());
            verify(bookings).saveAndFlush(booking);
        }

        @Test
        @DisplayName("3 days at 5 euro with 30 euro of deposit: 15 of rental, 45 to pay")
        void summaryOfThreeDays() throws BookingException {
            BookingSummary summary = service.summary(drill, TODAY.plusDays(1), TODAY.plusDays(3));

            assertEquals(3, summary.days());
            assertEquals(0, new BigDecimal("5").compareTo(summary.pricePerDay()));
            assertEquals(0, new BigDecimal("15").compareTo(summary.rentalTotal()));
            assertEquals(0, new BigDecimal("30").compareTo(summary.deposit()));
            assertEquals(0, new BigDecimal("45").compareTo(summary.totalToPay()));
            verify(bookings, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("a single day counts 1")
        void singleDayCountsOne() throws BookingException {
            BookingSummary summary = service.summary(drill, TODAY, TODAY);
            Booking booking = service.request(drill, TODAY, TODAY);

            assertEquals(1, summary.days());
            assertEquals(0, new BigDecimal("35").compareTo(summary.totalToPay()));
            assertEquals(1, booking.getDays());
            assertEquals(0, new BigDecimal("5").compareTo(booking.getTotal()));
        }

        @Test
        @DisplayName("an interval on two adjacent availability periods is accepted")
        void adjacentPeriods() throws BookingException {
            when(availabilities.findByItemIdOrderByStartDateAsc(10L)).thenReturn(List.of(
                    new Availability(drill, TODAY, TODAY.plusDays(3)),
                    new Availability(drill, TODAY.plusDays(4), TODAY.plusDays(8))));

            assertEquals(4, service.request(drill, TODAY.plusDays(2), TODAY.plusDays(5)).getDays());
        }
    }

    @Nested
    @DisplayName("is refused")
    class Refused {

        @Test
        @DisplayName("when the start is in the past")
        void startInThePast() {
            assertRefused(Field.START_DATE, "Il noleggio non può iniziare nel passato",
                    TODAY.minusDays(1), TODAY.plusDays(1));
        }

        @Test
        @DisplayName("when the owner requests his own item")
        void ownItem() {
            when(auth.currentUser()).thenReturn(Optional.of(mario));

            assertRefused(null, "Non puoi prenotare un tuo oggetto", TODAY.plusDays(1), TODAY.plusDays(2));
        }

        @ParameterizedTest(name = "dal giorno {0} al giorno {1}")
        @CsvSource({ "9, 12", "11, 13" })
        @DisplayName("when the dates are outside the availability")
        void outsideAvailability(int startOffset, int endOffset) {
            assertRefused(null, "L'oggetto non è disponibile in queste date",
                    TODAY.plusDays(startOffset), TODAY.plusDays(endOffset));
        }

        @Test
        @DisplayName("when the item has no availability at all")
        void noAvailability() {
            when(availabilities.findByItemIdOrderByStartDateAsc(10L)).thenReturn(List.of());

            assertRefused(null, "L'oggetto non è disponibile in queste date", TODAY, TODAY);
        }

        @Test
        @DisplayName("when the dates overlap a confirmed booking")
        void overlapsConfirmed() {
            when(bookings.existsOverlapping(10L, TODAY.plusDays(2), TODAY.plusDays(4),
                    BookingService.BLOCKING_STATUSES)).thenReturn(true);

            assertRefused(null, "Date già prenotate", TODAY.plusDays(2), TODAY.plusDays(4));
        }

        @Test
        @DisplayName("without login")
        void notLoggedIn() {
            when(auth.currentUser()).thenReturn(Optional.empty());

            assertRefused(null, "Accedi per prenotare", TODAY.plusDays(1), TODAY.plusDays(2));
        }

        @Test
        @DisplayName("when the end is before the start")
        void endBeforeStart() {
            assertRefused(Field.END_DATE, "La data di fine non può precedere la data di inizio",
                    TODAY.plusDays(5), TODAY.plusDays(2));
        }

        @Test
        @DisplayName("when a date is missing")
        void missingDate() {
            assertRefused(Field.START_DATE, "Campo obbligatorio", null, TODAY);
            assertRefused(Field.END_DATE, "Campo obbligatorio", TODAY, null);
        }

        @Test
        @DisplayName("when the listing has been suspended")
        void suspendedItem() {
            drill.suspend();

            assertRefused(null, "Questo annuncio non è più disponibile", TODAY.plusDays(1), TODAY.plusDays(2));
        }

        private void assertRefused(Field field, String message, LocalDate start, LocalDate end) {
            BookingException error = assertThrows(BookingException.class, () -> service.request(drill, start, end));
            BookingException again = assertThrows(BookingException.class, () -> service.summary(drill, start, end));

            assertEquals(field, error.getField());
            assertEquals(message, error.getMessage());
            assertEquals(message, again.getMessage());
            verify(bookings, never()).saveAndFlush(any());
        }
    }

    @Test
    @DisplayName("only confirmed and in progress bookings block the dates, pending ones do not")
    void pendingDoesNotBlock() {
        assertTrue(BookingService.BLOCKING_STATUSES.contains(BookingStatus.CONFIRMED));
        assertTrue(BookingService.BLOCKING_STATUSES.contains(BookingStatus.IN_PROGRESS));
        assertFalse(BookingService.BLOCKING_STATUSES.contains(BookingStatus.PENDING));
        assertFalse(BookingService.BLOCKING_STATUSES.contains(BookingStatus.REJECTED));
        assertFalse(BookingService.BLOCKING_STATUSES.contains(BookingStatus.CANCELLED));
        assertFalse(BookingService.BLOCKING_STATUSES.contains(BookingStatus.COMPLETED));
    }

    @ParameterizedTest(name = "dal giorno {0} al giorno {1}: {2} giorni")
    @CsvSource({ "1, 1, 1", "1, 3, 3", "1, 7, 7", "28, 3, 6" })
    @DisplayName("days are counted with ChronoUnit.DAYS.between(start, end) + 1")
    void days(int startDay, int endDay, long expected) {
        // A start day after the end day means the rental starts in November.
        int startMonth = 12;
        if (startDay > endDay) {
            startMonth = 11;
        }
        LocalDate start = LocalDate.of(2026, startMonth, startDay);
        LocalDate end = LocalDate.of(2026, 12, endDay);

        assertEquals(expected, BookingService.days(start, end));
    }

    @Test
    @DisplayName("database down: the service is reported as unavailable")
    void databaseDown() {
        when(bookings.existsOverlapping(anyLong(), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertThrows(DatabaseUnavailableException.class,
                () -> service.request(drill, TODAY.plusDays(1), TODAY.plusDays(2)));
    }
}
