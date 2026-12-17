package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
 * Task #200, user story #154: what happens when the price is wrong or the
 * save fails, with mocks.
 *
 * <p>Why mocks here: a save that fails is easy to simulate with a mock
 * repository and hard to provoke on H2, as in {@link BookingPaymentTest}. The
 * repository returns a separate copy of the booking, as JPA does, so the
 * object held by the screen can be checked after the failure.
 */
@DisplayName("#200 BookingService.accept con prezzo concordato: salvataggio fallito e controlli prima della transazione")
class BookingAgreedPriceSaveFailureTest {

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
        service = new BookingService(bookings, mock(ItemRepository.class), mock(AvailabilityRepository.class),
                auth, mock(PlatformTransactionManager.class));

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        drill = new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20.00"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        // Mario, the owner, is logged in.
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        when(bookings.save(any(Booking.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("criterio 9: il salvataggio fallisce → errore del database, la richiesta sullo schermo resta com'era")
    void failedSaveKeepsRequestAsItWas() {
        Booking onScreen = pendingRequest();
        storedCopyOf(onScreen);
        doThrow(new DataAccessResourceFailureException("database down")).when(bookings).flush();

        assertThrows(DatabaseUnavailableException.class,
                () -> service.accept(onScreen, new BigDecimal("6.00")));

        // The service never changes the object passed by the screen.
        assertEquals(BookingStatus.PENDING, onScreen.getStatus());
        assertEquals(new BigDecimal("8.50"), onScreen.getPricePerDay());
        assertEquals(new BigDecimal("25.50"), onScreen.getTotal());
    }

    @Test
    @DisplayName("criteri 3 e 4 controllati prima di aprire la transazione: il database non viene letto")
    void wrongPriceIsCheckedBeforeTheTransaction() {
        Booking onScreen = pendingRequest();

        BookingException zero = assertThrows(BookingException.class,
                () -> service.accept(onScreen, BigDecimal.ZERO));
        BookingException higher = assertThrows(BookingException.class,
                () -> service.accept(onScreen, new BigDecimal("9.00")));

        assertEquals("Il prezzo deve essere maggiore di 0", zero.getMessage());
        assertEquals("Il prezzo concordato non può superare quello della richiesta", higher.getMessage());
        verify(bookings, never()).findById(any());
    }

    @Test
    @DisplayName("con un prezzo valido viene salvata la copia letta dal database, con il nuovo totale")
    void savesTheCopyReadFromTheDatabase() throws BookingException {
        Booking onScreen = pendingRequest();
        Booking inDatabase = storedCopyOf(onScreen);

        Booking saved = service.accept(onScreen, new BigDecimal("6.00"));

        verify(bookings).save(inDatabase);
        assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
        assertEquals(new BigDecimal("18.00"), saved.getTotal());
        assertEquals(new BigDecimal("20.00"), saved.getDeposit());
    }

    /** A PENDING request of Laura: 3 days from tomorrow, 8.50 per day, total 25.50. */
    private Booking pendingRequest() {
        LocalDate start = LocalDate.now().plusDays(1);
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", 100L);
        return booking;
    }

    /** A separate copy in the mock repository, which plays the row in the database. */
    private Booking storedCopyOf(Booking onScreen) {
        Booking copy = pendingRequest();
        when(bookings.findById(onScreen.getId())).thenReturn(Optional.of(copy));
        return copy;
    }
}
