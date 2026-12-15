package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.AvailabilityException;
import it.unicas.se.affittalo.error.AvailabilityException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;

@DisplayName("AvailabilityService: availability periods of an item")
class AvailabilityServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private AvailabilityRepository availabilities;
    private AuthService auth;
    private AvailabilityService service;

    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() {
        availabilities = mock(AvailabilityRepository.class);
        auth = mock(AuthService.class);
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new AvailabilityService(availabilities, auth, mock(PlatformTransactionManager.class), clock);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
        drill = new Item("Trapano", null, new BigDecimal("8.50"), BigDecimal.ZERO, mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        when(auth.currentUser()).thenReturn(Optional.of(mario));
        when(availabilities.saveAndFlush(any(Availability.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("the owner adds a valid period and it is saved")
    void ownerAddsPeriod() throws AvailabilityException {
        Availability added = service.add(drill, TODAY, TODAY.plusDays(6));

        assertSame(drill, added.getItem());
        assertEquals(TODAY, added.getStartDate());
        assertEquals(TODAY.plusDays(6), added.getEndDate());
        verify(availabilities).saveAndFlush(added);
    }

    @Test
    @DisplayName("the confirmation shown after saving is «Periodo salvato» (criterion 7 of #4)")
    void savedMessage() {
        // Written by hand, not read from the constant: a text changed by mistake makes this test fail.
        assertEquals("Periodo salvato", AvailabilityService.ADDED);
    }

    @Test
    @DisplayName("a single day is a valid period")
    void singleDay() throws AvailabilityException {
        Availability added = service.add(drill, TODAY.plusDays(3), TODAY.plusDays(3));

        assertEquals(added.getStartDate(), added.getEndDate());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', nullValues = "null", textBlock = """
            inizio mancante        | null | 3    | START_DATE | Campo obbligatorio
            fine mancante          | 1    | null | END_DATE   | Campo obbligatorio
            inizio nel passato     | -1   | 3    | START_DATE | Il periodo non può iniziare nel passato
            fine prima dell'inizio | 5    | 2    | END_DATE   | La data di fine deve essere uguale o successiva a quella di inizio
            """)
    @DisplayName("wrong dates are refused on the right field")
    void wrongDates(String name, Integer startOffset, Integer endOffset, Field field, String message) {
        LocalDate start = dayFromToday(startOffset);
        LocalDate end = dayFromToday(endOffset);

        AvailabilityException error = assertThrows(AvailabilityException.class, () -> service.add(drill, start, end));

        assertEquals(field, error.getField());
        assertEquals(message, error.getMessage());
        verify(availabilities, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a period overlapping another one is refused")
    void overlappingPeriod() {
        when(availabilities.existsOverlapping(10L, TODAY.plusDays(2), TODAY.plusDays(8))).thenReturn(true);

        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, TODAY.plusDays(2), TODAY.plusDays(8)));

        assertEquals("Il periodo si sovrappone a uno già inserito", error.getMessage());
        verify(availabilities, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("only the owner can add a period")
    void notOwner() {
        when(auth.currentUser()).thenReturn(Optional.of(laura));

        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, TODAY, TODAY.plusDays(1)));

        assertNull(error.getField());
        assertEquals("Puoi gestire la disponibilità solo dei tuoi oggetti", error.getMessage());
    }

    @Test
    @DisplayName("without login nothing can be added")
    void notLoggedIn() {
        when(auth.currentUser()).thenReturn(Optional.empty());

        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, TODAY, TODAY.plusDays(1)));

        assertEquals("Accedi per gestire la disponibilità", error.getMessage());
    }

    @Test
    @DisplayName("the owner removes a period")
    void ownerRemovesPeriod() throws AvailabilityException {
        Availability period = new Availability(drill, TODAY, TODAY.plusDays(2));

        service.remove(period);

        verify(availabilities).delete(period);
    }

    @Test
    @DisplayName("periods are read in date order from the repository")
    void periodsOfItem() {
        List<Availability> periods = List.of(new Availability(drill, TODAY, TODAY.plusDays(2)));
        when(availabilities.findByItemIdOrderByStartDateAsc(10L)).thenReturn(periods);

        assertEquals(periods, service.periodsOf(drill));
        assertTrue(service.periodsOf(null).isEmpty());
    }

    @Test
    @DisplayName("database down while reading: the service is reported as unavailable")
    void databaseDown() {
        when(availabilities.findByItemIdOrderByStartDateAsc(10L))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertThrows(DatabaseUnavailableException.class, () -> service.periodsOf(drill));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            dentro un periodo                 | 2  | 4  | true
            esattamente un periodo            | 1  | 5  | true
            su due periodi attaccati          | 4  | 7  | true
            fino all'ultimo giorno            | 6  | 10 | true
            inizia prima                      | 0  | 3  | false
            finisce dopo                      | 8  | 11 | false
            attraversa un buco                | 9  | 13 | false
            tutto nel buco                    | 11 | 12 | false
            """)
    @DisplayName("an item is available only if every day of the period is covered")
    void coverage(String name, int startOffset, int endOffset, boolean expected) {
        List<Availability> periods = List.of(
                new Availability(drill, TODAY.plusDays(1), TODAY.plusDays(5)),
                new Availability(drill, TODAY.plusDays(6), TODAY.plusDays(10)),
                new Availability(drill, TODAY.plusDays(13), TODAY.plusDays(20)));

        assertEquals(expected, AvailabilityService.covers(periods, TODAY.plusDays(startOffset), TODAY.plusDays(endOffset)));
    }

    @Test
    @DisplayName("an item with no periods is never available")
    void noPeriods() {
        when(availabilities.findByItemIdOrderByStartDateAsc(10L)).thenReturn(List.of());

        assertFalse(service.isAvailable(drill, TODAY, TODAY));
    }

    /** The day that many days after TODAY, or null if there is no offset (the "empty field" case). */
    private static LocalDate dayFromToday(Integer offset) {
        if (offset == null) {
            return null;
        }
        return TODAY.plusDays(offset);
    }
}
