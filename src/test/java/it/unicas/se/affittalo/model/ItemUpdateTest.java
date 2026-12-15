package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@link Item#update} (task #177, user story #158): the same rules as the
 * constructor, and a wrong value leaves the item exactly as it was.
 * Without Spring and without a database.
 */
@DisplayName("#177 Item.update")
class ItemUpdateTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final City SORA =
            new City("Sora", "FR", new BigDecimal("41.718000"), new BigDecimal("13.613000"));
    private static final Category DIY = new Category("Fai da te");
    private static final Category GARDEN = new Category("Giardino");
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);

    private Item item;
    private LocalDateTime publishedAt;

    @BeforeEach
    void setUp() {
        item = new Item("Trapano Bosch", "700 W", new BigDecimal("8.50"), new BigDecimal("30.00"),
                MARIO, DIY, CASSINO);
        publishedAt = item.getPublishedAt();
    }

    @Test
    @DisplayName("valid data: every field the owner fills in is changed, title and description trimmed")
    void changesTheData() {
        item.update("  Tagliasiepi  ", "  Elettrico, 500 W ", new BigDecimal("12.00"), BigDecimal.ZERO,
                GARDEN, SORA);

        assertEquals("Tagliasiepi", item.getTitle());
        assertEquals("Elettrico, 500 W", item.getDescription());
        assertEquals(new BigDecimal("12.00"), item.getPricePerDay());
        assertEquals(BigDecimal.ZERO, item.getDeposit());
        assertSame(GARDEN, item.getCategory());
        assertSame(SORA, item.getCity());
    }

    @Test
    @DisplayName("owner, status and publication date do not change")
    void keepsOwnerStatusAndDate() {
        item.suspend();

        item.update("Tagliasiepi", null, BigDecimal.TEN, BigDecimal.ZERO, GARDEN, SORA);

        assertSame(MARIO, item.getOwner());
        assertEquals(ItemStatus.SUSPENDED, item.getStatus(), "a suspended listing stays suspended");
        assertEquals(publishedAt, item.getPublishedAt(), "editing does not publish again");
    }

    @Test
    @DisplayName("a blank description becomes null, as in the constructor")
    void blankDescriptionBecomesNull() {
        item.update("Trapano Bosch", "   ", BigDecimal.TEN, BigDecimal.ZERO, DIY, CASSINO);

        assertNull(item.getDescription());
    }

    @ParameterizedTest(name = "price \"{0}\" is refused and nothing changes")
    @NullSource
    @ValueSource(strings = { "0", "0.00", "-0.01" })
    void refusesAPriceThatIsNotPositive(String price) {
        BigDecimal value = amount(price);

        assertThrows(IllegalArgumentException.class,
                () -> item.update("Nuovo titolo", "Nuova", value, BigDecimal.ZERO, GARDEN, SORA));

        assertUnchanged();
    }

    @ParameterizedTest(name = "deposit \"{0}\" is refused and nothing changes")
    @NullSource
    @ValueSource(strings = { "-0.01", "-5" })
    void refusesANegativeDeposit(String deposit) {
        BigDecimal value = amount(deposit);

        assertThrows(IllegalArgumentException.class,
                () -> item.update("Nuovo titolo", "Nuova", BigDecimal.TEN, value, GARDEN, SORA));

        assertUnchanged();
    }

    @Test
    @DisplayName("title, category and city are required; a refusal changes nothing")
    void requiredFields() {
        BigDecimal price = BigDecimal.TEN;
        BigDecimal deposit = BigDecimal.ZERO;

        assertThrows(IllegalArgumentException.class, () -> item.update(" ", "Nuova", price, deposit, GARDEN, SORA));
        assertThrows(IllegalArgumentException.class, () -> item.update(null, "Nuova", price, deposit, GARDEN, SORA));
        assertThrows(IllegalArgumentException.class, () -> item.update("T", "Nuova", price, deposit, null, SORA));
        assertThrows(IllegalArgumentException.class, () -> item.update("T", "Nuova", price, deposit, GARDEN, null));

        assertUnchanged();
    }

    /** The item still has the data of {@link #setUp()}: no field half changed. */
    private void assertUnchanged() {
        assertEquals("Trapano Bosch", item.getTitle());
        assertEquals("700 W", item.getDescription());
        assertEquals(new BigDecimal("8.50"), item.getPricePerDay());
        assertEquals(new BigDecimal("30.00"), item.getDeposit());
        assertSame(DIY, item.getCategory());
        assertSame(CASSINO, item.getCity());
    }

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
