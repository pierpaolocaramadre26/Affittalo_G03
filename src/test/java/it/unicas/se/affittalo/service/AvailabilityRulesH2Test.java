package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.AvailabilityException;
import it.unicas.se.affittalo.error.AvailabilityException.Field;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;

/**
 * The rules on availability periods, one test per rule (Taiga task #107,
 * user story #4, criteria 3, 4, 5 and 7).
 *
 * <p>Why a test on H2 and not only with mocks: {@code AvailabilityServiceTest}
 * replaces the repository with a mock, so the answer to "does this period
 * overlap another one?" is decided by the test itself. But the overlap rule
 * lives in the query {@code AvailabilityRepository.existsOverlapping}, and
 * only a real database can tell a partial overlap from two adjacent periods.
 * Here {@link AvailabilityService} talks to the real repository on H2.
 *
 * <p>Two things are replaced on purpose:
 * <ul>
 *   <li>the clock is fixed on {@link #TODAY}, so "in the past" means the same
 *       thing whatever day the tests are run;</li>
 *   <li>{@link AuthService} is a mock: who is logged in is part of the
 *       scenario (the owner or another user), not something to test here.</li>
 * </ul>
 *
 * <p>The scenario, in December 2026 (today is the 1st):
 * <pre>
 *   day       1 . . . . . . . . 10 11 . . . . . . . 20
 *   existing  [=================]                         1 - 10
 *   adjacent                       [=================]    11 - 20  accepted
 *   partial           [==============]                     5 - 15  refused
 *   contained     [=======]                                3 -  7  refused
 * </pre>
 *
 * <p>Every message is written by hand, exactly as in the acceptance criteria,
 * and not read from the constants of the service: if a text changes by
 * mistake, the test fails (Definition of Done: exact messages).
 *
 * <p>{@code @DataJpaTest} runs each test in a transaction that is rolled back
 * at the end, so every test starts from an empty table.
 */
@DataJpaTest
@DisplayName("AvailabilityService on H2: the rules on periods (task #107)")
class AvailabilityRulesH2Test {

    /** The day the tests "are run": a fixed date, never the real today. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    /** Shortcut for "the given day of December 2026", to keep the tests readable. */
    private static LocalDate december(int day) {
        return LocalDate.of(2026, 12, day);
    }

    @Autowired private TestEntityManager entityManager;
    @Autowired private AvailabilityRepository availabilities;
    @Autowired private PlatformTransactionManager transactionManager;

    private AuthService auth;
    private AvailabilityService service;

    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() {
        // Owner, item and the other rows the item needs, saved in H2.
        City cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        laura = entityManager.persist(new User("Laura", "Bianchi", "laura@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        drill = entityManager.persist(new Item("Trapano", null, new BigDecimal("8.50"),
                new BigDecimal("30.00"), mario, diy, cassino));
        entityManager.flush();

        // By default the owner is logged in; the "not owner" test changes it.
        auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario));

        // The package-private constructor accepts a clock: here a fixed one.
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new AvailabilityService(availabilities, auth, transactionManager, clock);
    }

    /** The period from the 1st to the 10th, saved through the service like the screen does. */
    private void existingPeriod() throws AvailabilityException {
        service.add(drill, december(1), december(10));
    }

    /** The periods of the drill as they are in the database, not in Hibernate's memory. */
    private List<Availability> savedPeriods() {
        entityManager.flush();
        entityManager.clear();
        return availabilities.findByItemIdOrderByStartDateAsc(drill.getId());
    }

    // ------------------------------------------------------------------
    // Rule 1: a valid period is saved (criterion 7)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a valid period is saved in the database and the confirmation is «Periodo salvato»")
    void validPeriodIsSaved() throws AvailabilityException {
        service.add(drill, december(1), december(10));

        // The row really is in the table, with the dates we gave.
        List<Availability> periods = savedPeriods();
        assertEquals(1, periods.size());
        assertEquals(december(1), periods.get(0).getStartDate());
        assertEquals(december(10), periods.get(0).getEndDate());

        // Criterion 7: the screen shows this text only after add() has returned.
        assertEquals("Periodo salvato", AvailabilityService.ADDED);
    }

    // ------------------------------------------------------------------
    // Rule 2: the end before the start is refused (criterion 3)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("an end date before the start date is refused with the message of criterion 3")
    void endBeforeStartIsRefused() {
        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, december(10), december(5)));

        // The message is shown next to the end date: that is the field to correct.
        assertEquals(Field.END_DATE, error.getField());
        assertEquals("La data di fine deve essere uguale o successiva a quella di inizio", error.getMessage());
        assertEquals(List.of(), savedPeriods());
    }

    // ------------------------------------------------------------------
    // Rule 3: a start in the past is refused (criterion 4)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a start date before today is refused with the message of criterion 4")
    void startInThePastIsRefused() {
        // Yesterday is enough: the rule is "before today", not "long ago".
        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, TODAY.minusDays(1), december(5)));

        assertEquals(Field.START_DATE, error.getField());
        assertEquals("Il periodo non può iniziare nel passato", error.getMessage());
        assertEquals(List.of(), savedPeriods());
    }

    // ------------------------------------------------------------------
    // Rule 4: a partial overlap is refused (criterion 5)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a period that partly overlaps another one is refused with the message of criterion 5")
    void partialOverlapIsRefused() throws AvailabilityException {
        existingPeriod();

        // 5 - 15 shares the days 5 to 10 with 1 - 10.
        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, december(5), december(15)));

        assertEquals("Il periodo si sovrappone a uno già inserito", error.getMessage());
        // Only the first period is in the table.
        assertEquals(1, savedPeriods().size());
    }

    // ------------------------------------------------------------------
    // Rule 5: a period inside another one is refused (criterion 5)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a period contained in another one is refused with the message of criterion 5")
    void containedPeriodIsRefused() throws AvailabilityException {
        existingPeriod();

        // 3 - 7 lies completely inside 1 - 10: no end of it sticks out.
        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, december(3), december(7)));

        assertEquals("Il periodo si sovrappone a uno già inserito", error.getMessage());
        assertEquals(1, savedPeriods().size());
    }

    // ------------------------------------------------------------------
    // Rule 6: adjacent periods are accepted (end 10, start 11)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a period starting the day after another one ends is accepted (end 10, start 11)")
    void adjacentPeriodsAreAccepted() throws AvailabilityException {
        existingPeriod();

        // Both dates are included: 1 - 10 and 11 - 20 share no day.
        service.add(drill, december(11), december(20));

        List<Availability> periods = savedPeriods();
        assertEquals(2, periods.size());
        assertEquals(december(10), periods.get(0).getEndDate());
        assertEquals(december(11), periods.get(1).getStartDate());
    }

    @Test
    @DisplayName("the other side of the boundary: a period starting on the last day of another one is refused")
    void sharingTheLastDayIsRefused() throws AvailabilityException {
        existingPeriod();

        // One day less than the previous test: 10 - 20 shares the 10th with 1 - 10.
        // Together the two tests show exactly where the rule draws the line.
        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, december(10), december(20)));

        assertEquals("Il periodo si sovrappone a uno già inserito", error.getMessage());
        assertEquals(1, savedPeriods().size());
    }

    // ------------------------------------------------------------------
    // Rule 7: only the owner can add a period
    // ------------------------------------------------------------------

    @Test
    @DisplayName("a user who is not the owner cannot add a period")
    void notOwnerIsRefused() {
        // Laura is logged in, but the drill belongs to Mario.
        when(auth.currentUser()).thenReturn(Optional.of(laura));

        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> service.add(drill, december(1), december(10)));

        // Not tied to a date field: the problem is who is asking, not what.
        assertNull(error.getField());
        assertEquals("Puoi gestire la disponibilità solo dei tuoi oggetti", error.getMessage());
        assertEquals(List.of(), savedPeriods());
    }
}
