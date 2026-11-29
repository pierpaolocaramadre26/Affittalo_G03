package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules of {@link City}, checked without Spring and without a database:
 * a constructor that validates is plain Java, and plain Java is tested with new.
 */
@DisplayName("City")
class CityTest {

    private static final BigDecimal LAT = new BigDecimal("41.492000");
    private static final BigDecimal LON = new BigDecimal("13.831000");

    @Test
    @DisplayName("trims the name and upper-cases the province")
    void normalizesNameAndProvince() {
        City city = new City("  Cassino ", "fr", LAT, LON);

        assertEquals("Cassino", city.getName());
        assertEquals("FR", city.getProvince());
    }

    @Test
    @DisplayName("is shown as \"Name (PR)\", the text of the ComboBoxes")
    void toStringForComboBoxes() {
        assertEquals("Cassino (FR)", new City("Cassino", "FR", LAT, LON).toString());
    }

    @ParameterizedTest(name = "name \"{0}\" is refused")
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void refusesABlankName(String name) {
        assertThrows(IllegalArgumentException.class, () -> new City(name, "FR", LAT, LON));
    }

    @ParameterizedTest(name = "province \"{0}\" is refused")
    @NullAndEmptySource
    @ValueSource(strings = { "F", "FRO" })
    void refusesAProvinceThatIsNotTwoLetters(String province) {
        assertThrows(IllegalArgumentException.class, () -> new City("Cassino", province, LAT, LON));
    }

    @Test
    @DisplayName("refuses missing or out-of-range coordinates")
    void refusesBadCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> new City("Cassino", "FR", null, LON));
        assertThrows(IllegalArgumentException.class, () -> new City("Cassino", "FR", LAT, null));
        assertThrows(IllegalArgumentException.class, () -> new City("Cassino", "FR", new BigDecimal("90.1"), LON));
        assertThrows(IllegalArgumentException.class, () -> new City("Cassino", "FR", LAT, new BigDecimal("-180.5")));
    }

    @Test
    @DisplayName("two cities not saved yet are different, even with the same data")
    void unsavedCitiesAreDifferent() {
        assertNotEquals(new City("Cassino", "FR", LAT, LON), new City("Cassino", "FR", LAT, LON));
    }
}
