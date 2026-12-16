package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;

/**
 * AvailabilityRepository on an in-memory H2 database (Taiga task #105,
 * user story #4, base for criteria 1, 5 and 6).
 *
 * <p>Done when a test on H2 saves a period, finds it again by item and finds
 * the overlap: see {@link #savesFindsByItemAndFindsTheOverlap()}. The other
 * tests check the two methods one case at a time.
 *
 * <p>The overlap query of {@link AvailabilityRepository#existsOverlapping}
 * uses the classic rule for two intervals A and B with both ends included:
 * they overlap when {@code startA <= endB} and {@code startB <= endA}.
 * Because the dates are included, two periods that share one single day
 * overlap, while two periods that only touch (10 and 11) do not.
 *
 * <p>Here the repository is tested alone, without {@link
 * it.unicas.se.affittalo.service.AvailabilityService}: the rules of the
 * service (owner, dates in the past, messages) are tested in
 * {@code AvailabilityServiceTest} and {@code AvailabilityRulesH2Test}.
 *
 * <p>{@code @DataJpaTest} rolls back every test, so each starts from empty tables.
 */
@DataJpaTest
@DisplayName("AvailabilityRepository on H2 (task #105)")
class AvailabilityRepositoryTest {

    @Autowired
    private AvailabilityRepository availabilities;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;
    private Category diy;
    private City cassino;
    private Item drill;
    private Item ladder;

    /** Shortcut for "the given day of December 2026", to keep the tests readable. */
    private static LocalDate december(int day) {
        return LocalDate.of(2026, 12, day);
    }

    @BeforeEach
    void setUp() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        drill = savedItem("Trapano");
        ladder = savedItem("Scala");
    }

    private Item savedItem(String title) {
        return entityManager.persist(
                new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino));
    }

    private Availability savedPeriod(Item item, LocalDate start, LocalDate end) {
        return availabilities.save(new Availability(item, start, end));
    }

    /** Writes the pending INSERTs and empties Hibernate's memory: the next read really hits the database. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    // ------------------------------------------------------------------
    // The "done when" of the task, in one test
    // ------------------------------------------------------------------

    @Test
    @DisplayName("saves a period, finds it again by item and finds the overlap")
    void savesFindsByItemAndFindsTheOverlap() {
        Availability saved = savedPeriod(drill, december(1), december(10));
        flushAndClear();

        // Found again by item, read from the database and not from Hibernate's memory.
        List<Availability> periods = availabilities.findByItemIdOrderByStartDateAsc(drill.getId());
        assertEquals(1, periods.size());
        Availability read = periods.get(0);
        assertEquals(saved.getId(), read.getId());
        assertEquals(drill.getId(), read.getItem().getId());
        assertEquals(december(1), read.getStartDate());
        assertEquals(december(10), read.getEndDate());

        // 5 - 15 overlaps 1 - 10 (days 5 to 10 are shared).
        assertTrue(availabilities.existsOverlapping(drill.getId(), december(5), december(15)));
    }

    // ------------------------------------------------------------------
    // findByItemIdOrderByStartDateAsc
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("findByItemIdOrderByStartDateAsc")
    class FindByItem {

        @Test
        @DisplayName("returns the periods sorted by start date, whatever the order they were saved in")
        void sortedByStartDate() {
            // Saved on purpose in the "wrong" order.
            savedPeriod(drill, december(20), december(25));
            savedPeriod(drill, december(1), december(5));
            savedPeriod(drill, december(10), december(12));
            flushAndClear();

            List<LocalDate> starts = new ArrayList<>();
            for (Availability period : availabilities.findByItemIdOrderByStartDateAsc(drill.getId())) {
                starts.add(period.getStartDate());
            }
            assertEquals(List.of(december(1), december(10), december(20)), starts);
        }

        @Test
        @DisplayName("returns only the periods of the given item")
        void onlyTheGivenItem() {
            savedPeriod(drill, december(1), december(5));
            savedPeriod(ladder, december(2), december(3));
            savedPeriod(drill, december(10), december(12));
            flushAndClear();

            List<Availability> drillPeriods = availabilities.findByItemIdOrderByStartDateAsc(drill.getId());
            assertEquals(2, drillPeriods.size());
            for (Availability period : drillPeriods) {
                assertEquals(drill.getId(), period.getItem().getId());
            }

            assertEquals(1, availabilities.findByItemIdOrderByStartDateAsc(ladder.getId()).size());
        }

        @Test
        @DisplayName("returns an empty list (not null) for an item with no periods")
        void emptyListForItemWithoutPeriods() {
            savedPeriod(drill, december(1), december(5));
            flushAndClear();

            assertEquals(List.of(), availabilities.findByItemIdOrderByStartDateAsc(ladder.getId()));
        }
    }

    // ------------------------------------------------------------------
    // existsOverlapping
    // ------------------------------------------------------------------

    /**
     * One existing period, 10 - 20 December, and the period we ask about:
     *
     * <pre>
     *   day        5 . . . 9 10 . . . . . . . . . 20 21 . . 25
     *   existing          [=========================]
     * </pre>
     */
    @Nested
    @DisplayName("existsOverlapping, with the period 10 - 20 December already saved")
    class ExistsOverlapping {

        @BeforeEach
        void existingPeriod() {
            savedPeriod(drill, december(10), december(20));
            flushAndClear();
        }

        @ParameterizedTest(name = "{0} - {1}: {2}")
        @DisplayName("periods that share at least one day overlap")
        @CsvSource({
                "10, 20, same period",
                " 5, 15, starts before and ends inside",
                "15, 25, starts inside and ends after",
                "12, 18, contained in the existing one",
                " 5, 25, contains the existing one",
                " 5, 10, ends on the first day (one shared day)",
                "20, 25, starts on the last day (one shared day)",
                "15, 15, a single day inside",
        })
        void overlapping(int start, int end, String description) {
            assertTrue(availabilities.existsOverlapping(drill.getId(), december(start), december(end)),
                    description);
        }

        @ParameterizedTest(name = "{0} - {1}: {2}")
        @DisplayName("periods that share no day do not overlap")
        @CsvSource({
                " 1,  9, ends the day before (adjacent)",
                "21, 25, starts the day after (adjacent)",
                " 1,  5, completely before",
                "25, 31, completely after",
        })
        void notOverlapping(int start, int end, String description) {
            assertFalse(availabilities.existsOverlapping(drill.getId(), december(start), december(end)),
                    description);
        }

        @Test
        @DisplayName("a period of another item never overlaps, even with the same dates")
        void otherItemDoesNotCount() {
            assertFalse(availabilities.existsOverlapping(ladder.getId(), december(10), december(20)));
        }

        @Test
        @DisplayName("with several periods, finds the overlap with any of them, not only the first")
        void severalPeriods() {
            savedPeriod(drill, december(1), december(3));
            savedPeriod(drill, december(25), december(31));
            flushAndClear();

            // Free gaps between the three periods: 4 - 9 and 21 - 24.
            assertFalse(availabilities.existsOverlapping(drill.getId(), december(4), december(9)));
            assertFalse(availabilities.existsOverlapping(drill.getId(), december(21), december(24)));
            // Touches only the last period.
            assertTrue(availabilities.existsOverlapping(drill.getId(), december(24), december(26)));
        }
    }
}
