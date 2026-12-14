package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The domain rules of {@link Item} (user story #3, criteria 4 and 5), without
 * Spring and without a database.
 */
@DisplayName("Item")
class ItemTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);

    private static Item drill(BigDecimal price, BigDecimal deposit) {
        return new Item("Trapano Bosch", "700 W", price, deposit, MARIO, DIY, CASSINO);
    }

    @Test
    @DisplayName("a new item is ACTIVE and has a publication date")
    void newItemIsActive() {
        Item item = drill(new BigDecimal("8.50"), new BigDecimal("30.00"));

        assertEquals(ItemStatus.ACTIVE, item.getStatus());
        assertTrue(item.isActive());
        assertNotNull(item.getPublishedAt());
    }

    @ParameterizedTest(name = "price \"{0}\" is refused")
    @NullSource
    @ValueSource(strings = { "0", "0.00", "-0.01", "-5" })
    void refusesAPriceThatIsNotPositive(String price) {
        BigDecimal value = amount(price);

        assertFalse(Item.isValidPricePerDay(value));
        assertThrows(IllegalArgumentException.class, () -> drill(value, BigDecimal.ZERO));
    }

    @ParameterizedTest(name = "deposit \"{0}\" is refused")
    @NullSource
    @ValueSource(strings = { "-0.01", "-1" })
    void refusesANegativeDeposit(String deposit) {
        BigDecimal value = amount(deposit);

        assertFalse(Item.isValidDeposit(value));
        assertThrows(IllegalArgumentException.class, () -> drill(BigDecimal.TEN, value));
    }

    @Test
    @DisplayName("the smallest positive price and a zero deposit are accepted")
    void acceptsTheLimits() {
        assertTrue(Item.isValidPricePerDay(new BigDecimal("0.01")));
        assertTrue(Item.isValidDeposit(BigDecimal.ZERO));
        assertEquals(0, drill(new BigDecimal("0.01"), BigDecimal.ZERO).getDeposit().signum());
    }

    @Test
    @DisplayName("title, owner, category and city are required")
    void requiredFields() {
        BigDecimal price = BigDecimal.TEN;
        BigDecimal deposit = BigDecimal.ZERO;
        assertThrows(IllegalArgumentException.class, () -> new Item(" ", null, price, deposit, MARIO, DIY, CASSINO));
        assertThrows(IllegalArgumentException.class, () -> new Item("T", null, price, deposit, null, DIY, CASSINO));
        assertThrows(IllegalArgumentException.class, () -> new Item("T", null, price, deposit, MARIO, null, CASSINO));
        assertThrows(IllegalArgumentException.class, () -> new Item("T", null, price, deposit, MARIO, DIY, null));
    }

    @Test
    @DisplayName("a blank description is stored as null, because it is optional")
    void blankDescriptionBecomesNull() {
        Item item = new Item("Trapano", "   ", BigDecimal.TEN, BigDecimal.ZERO, MARIO, DIY, CASSINO);

        assertNull(item.getDescription());
    }

    @Test
    @DisplayName("suspend hides the item, reactivate shows it again")
    void suspendAndReactivate() {
        Item item = drill(BigDecimal.TEN, BigDecimal.ZERO);

        item.suspend();
        assertFalse(item.isActive());
        item.reactivate();
        assertTrue(item.isActive());
    }

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
