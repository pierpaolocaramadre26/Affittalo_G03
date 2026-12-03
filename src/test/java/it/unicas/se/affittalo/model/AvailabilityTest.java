package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rules of {@link Availability} (user story #96), without Spring and without a database. */
@DisplayName("Availability")
class AvailabilityTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);
    private static final Item DRILL = new Item("Trapano Bosch", null, new BigDecimal("8.50"),
            new BigDecimal("30.00"), MARIO, new Category("Fai da te"), CASSINO);

    private static final LocalDate MAY_5 = LocalDate.of(2027, 5, 5);
    private static final LocalDate MAY_7 = LocalDate.of(2027, 5, 7);

    @Test
    @DisplayName("keeps item and dates")
    void keepsItemAndDates() {
        Availability availability = new Availability(DRILL, MAY_5, MAY_7);

        assertEquals(DRILL, availability.getItem());
        assertEquals(MAY_5, availability.getStartDate());
        assertEquals(MAY_7, availability.getEndDate());
    }

    @Test
    @DisplayName("a period of a single day (start = end) is allowed")
    void singleDayIsAllowed() {
        assertTrue(Availability.isValidPeriod(MAY_5, MAY_5));
        assertEquals(MAY_5, new Availability(DRILL, MAY_5, MAY_5).getEndDate());
    }

    @Test
    @DisplayName("inverted dates are refused: the object cannot even be created")
    void invertedDatesAreRefused() {
        assertFalse(Availability.isValidPeriod(MAY_7, MAY_5));
        assertThrows(IllegalArgumentException.class, () -> new Availability(DRILL, MAY_7, MAY_5));
    }

    @Test
    @DisplayName("null item or null dates are refused")
    void nullsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Availability(null, MAY_5, MAY_7));
        assertThrows(IllegalArgumentException.class, () -> new Availability(DRILL, null, MAY_7));
        assertThrows(IllegalArgumentException.class, () -> new Availability(DRILL, MAY_5, null));
    }
}
