package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;

/**
 * The search query of task #109 (user story #9) on an in-memory H2 database:
 * {@link ItemRepository#searchActive}, with keyword, dates, maximum price,
 * category and city, each optional.
 *
 * <p>The data (December 2026, published from the oldest to the newest):
 * <pre>
 *   item             price  category   city       availability       bookings
 *   Trapano Bosch     8.50  Fai da te  Cassino    1-31               CONFIRMED 10-12
 *   Tenda 4 posti    15.00  Campeggio  Frosinone  1-20               PENDING 10-12, REJECTED 5-6
 *   Avvitatore       20.00  Fai da te  Frosinone  1-10 and 11-20     IN_PROGRESS 2-3
 *     (description: «Più leggero di un trapano»)
 *   Bicicletta       12.00  Campeggio  Cassino    none               none
 *     (no description)
 *   Trapano vecchio   5.00  Fai da te  Cassino    1-31               none   SUSPENDED: never returned
 * </pre>
 */
@DataJpaTest
@DisplayName("ItemRepository: search by keyword, dates and maximum price (#109)")
class ItemSearchQueryTest {

    /** The states that make an item busy, as BookingService.BLOCKING_STATUSES. */
    private static final Set<BookingStatus> BLOCKING = Set.of(BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS);

    private static final String DRILL = "Trapano Bosch";
    private static final String TENT = "Tenda 4 posti";
    private static final String SCREWDRIVER = "Avvitatore";
    private static final String BIKE = "Bicicletta";

    /** Every active item, newest first: the answer with no filter. */
    private static final List<String> ALL_NEWEST_FIRST = List.of(BIKE, SCREWDRIVER, TENT, DRILL);

    @Autowired
    private ItemRepository items;

    @Autowired
    private TestEntityManager entityManager;

    private Category diy;
    private Category camping;
    private City cassino;
    private City frosinone;

    @BeforeEach
    void setUp() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        frosinone = entityManager.persist(
                new City("Frosinone", "FR", new BigDecimal("41.639600"), new BigDecimal("13.342600")));
        diy = entityManager.persist(new Category("Fai da te"));
        camping = entityManager.persist(new Category("Campeggio"));
        User mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        User luca = entityManager.persist(new User("Luca", "Bianchi", "luca@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", frosinone));

        Item drill = item(DRILL, "Avvitatore a batteria con due punte", "8.50", mario, diy, cassino, 1);
        period(drill, 1, 31);
        booking(drill, luca, 10, 12, BookingStatus.CONFIRMED);

        Item tent = item(TENT, "Tenda da campeggio con zanzariera", "15.00", mario, camping, frosinone, 2);
        period(tent, 1, 20);
        booking(tent, luca, 10, 12, BookingStatus.PENDING);
        booking(tent, luca, 5, 6, BookingStatus.REJECTED);

        Item screwdriver = item(SCREWDRIVER, "Più leggero di un trapano", "20.00", mario, diy, frosinone, 3);
        period(screwdriver, 1, 10);
        period(screwdriver, 11, 20);
        booking(screwdriver, luca, 2, 3, BookingStatus.IN_PROGRESS);

        item(BIKE, null, "12.00", mario, camping, cassino, 4);

        Item oldDrill = item("Trapano vecchio", "Funziona ancora", "5.00", mario, diy, cassino, 5);
        oldDrill.suspend();
        period(oldDrill, 1, 31);

        entityManager.flush();
        // Empty Hibernate's memory: every read below really comes from the database.
        entityManager.clear();
    }

    // ---------------------------------------------------------------- helpers

    private static LocalDate dec(int day) {
        return LocalDate.of(2026, 12, day);
    }

    /** An item published on day {@code publishedDay} of November, so the order is known. */
    private Item item(String title, String description, String price, User owner,
                      Category category, City city, int publishedDay) {
        Item item = new Item(title, description, new BigDecimal(price), new BigDecimal("30.00"),
                owner, category, city);
        ReflectionTestUtils.setField(item, "publishedAt", LocalDateTime.of(2026, 11, publishedDay, 10, 0));
        return entityManager.persist(item);
    }

    private void period(Item item, int fromDay, int toDay) {
        entityManager.persist(new Availability(item, dec(fromDay), dec(toDay)));
    }

    /** A booking in the given state: the constructor makes it PENDING, then we move it. */
    private void booking(Item item, User renter, int fromDay, int toDay, BookingStatus status) {
        Booking booking = new Booking(item, renter, dec(fromDay), dec(toDay));
        ReflectionTestUtils.setField(booking, "status", status);
        entityManager.persist(booking);
    }

    private static List<String> titles(List<Item> found) {
        List<String> titles = new ArrayList<>();
        for (Item item : found) {
            titles.add(item.getTitle());
        }
        return titles;
    }

    /** Only the dates: the other filters off. */
    private List<String> between(int fromDay, int toDay) {
        return titles(items.searchActive(null, dec(fromDay), dec(toDay), null, null, null, BLOCKING));
    }

    // ------------------------------------------------------------ no filter

    @Test
    @DisplayName("no filter: every active item, newest first, never the suspended one")
    void noFilter() {
        assertEquals(ALL_NEWEST_FIRST,
                titles(items.searchActive(null, null, null, null, null, null, BLOCKING)));
    }

    // --------------------------------------------------------------- keyword

    @Nested
    @DisplayName("keyword")
    class Keyword {

        @Test
        @DisplayName("found in the title whatever its capital letters, and in the description")
        void titleAndDescription() {
            // «Trapano Bosch» by its title, «Avvitatore» by «... di un trapano».
            assertEquals(List.of(SCREWDRIVER, DRILL),
                    titles(items.searchActive("trapano", null, null, null, null, null, BLOCKING)));
        }

        @Test
        @DisplayName("a piece of a word is enough")
        void partOfWord() {
            assertEquals(List.of(DRILL),
                    titles(items.searchActive("bosc", null, null, null, null, null, BLOCKING)));
        }

        @Test
        @DisplayName("only in the description")
        void onlyDescription() {
            assertEquals(List.of(SCREWDRIVER),
                    titles(items.searchActive("leggero", null, null, null, null, null, BLOCKING)));
        }

        @Test
        @DisplayName("an item without description is still found by its title")
        void nullDescription() {
            assertEquals(List.of(BIKE),
                    titles(items.searchActive("bici", null, null, null, null, null, BLOCKING)));
        }

        @Test
        @DisplayName("no match: an empty list, not null")
        void noMatch() {
            assertTrue(items.searchActive("canoa", null, null, null, null, null, BLOCKING).isEmpty());
        }
    }

    // ----------------------------------------------------------- max price

    @Nested
    @DisplayName("maximum price")
    class MaxPrice {

        @Test
        @DisplayName("the limit itself is included")
        void limitIncluded() {
            assertEquals(List.of(BIKE, TENT, DRILL),
                    titles(items.searchActive(null, null, null, new BigDecimal("15.00"),
                            null, null, BLOCKING)));
        }

        @Test
        @DisplayName("below every price: nothing")
        void belowEveryPrice() {
            assertTrue(items.searchActive(null, null, null, new BigDecimal("1.00"),
                    null, null, BLOCKING).isEmpty());
        }
    }

    // ----------------------------------------------------------------- dates

    @Nested
    @DisplayName("dates")
    class Dates {

        @Test
        @DisplayName("PENDING and REJECTED bookings do not block, an item without availability never appears")
        void freeDays() {
            // 5-6: the tent has a REJECTED booking right there, the bike has no availability.
            assertEquals(List.of(SCREWDRIVER, TENT, DRILL), between(5, 6));
        }

        @Test
        @DisplayName("one day in common with a CONFIRMED booking is enough to hide the item")
        void confirmedOverlapsOneDay() {
            // The drill is booked 10-12: 12-14 shares day 12. The tent's booking 10-12 is only PENDING.
            assertEquals(List.of(SCREWDRIVER, TENT), between(12, 14));
        }

        @Test
        @DisplayName("a period that starts the day after a booking ends is free")
        void adjacentToBooking() {
            assertEquals(List.of(SCREWDRIVER, TENT, DRILL), between(13, 15));
        }

        @Test
        @DisplayName("an IN_PROGRESS booking blocks too")
        void inProgressBlocks() {
            assertEquals(List.of(TENT, DRILL), between(3, 4));
        }

        @Test
        @DisplayName("the availability must cover the whole period, its ends included")
        void wholePeriodCovered() {
            // The tent is available 1-20: 1-20 yes, 18-21 no.
            assertTrue(between(1, 20).contains(TENT));
            assertTrue(!between(18, 21).contains(TENT));
        }

        @Test
        @DisplayName("one single period must cover the dates: two adjacent periods are not joined")
        void twoAdjacentPeriodsAreNotJoined() {
            // The screwdriver is available 1-10 and 11-20: 9-12 needs both, so it is not found.
            // The drill is busy 10-12. Only the tent remains.
            assertEquals(List.of(TENT), between(9, 12));
        }

        @Test
        @DisplayName("a one-day rental")
        void oneDay() {
            assertEquals(List.of(SCREWDRIVER, TENT), between(10, 10));
        }

        @Test
        @DisplayName("only one of the two dates: the date filter is off")
        void onlyOneDate() {
            assertEquals(ALL_NEWEST_FIRST,
                    titles(items.searchActive(null, dec(10), null, null, null, null, BLOCKING)));
            assertEquals(ALL_NEWEST_FIRST,
                    titles(items.searchActive(null, null, dec(10), null, null, null, BLOCKING)));
        }
    }

    // ----------------------------------------------------- every combination

    /**
     * Five filters, each on or off: 2^5 = 32 combinations. For each filter we
     * write by hand which items it keeps; the right answer of a combination is
     * then the items kept by every filter switched on, in the order of
     * {@link #ALL_NEWEST_FIRST}.
     *
     * <ul>
     *   <li>keyword «trapano»: Trapano Bosch, Avvitatore (description)</li>
     *   <li>dates 5-6 December: Trapano Bosch, Tenda, Avvitatore</li>
     *   <li>maximum price 15.00: Trapano Bosch, Tenda, Bicicletta</li>
     *   <li>category «Fai da te»: Trapano Bosch, Avvitatore</li>
     *   <li>city Cassino: Trapano Bosch, Bicicletta</li>
     * </ul>
     */
    static List<Integer> everyCombination() {
        List<Integer> combinations = new ArrayList<>();
        for (int mask = 0; mask < 32; mask++) {
            combinations.add(mask);
        }
        return combinations;
    }

    @ParameterizedTest(name = "combination {0}")
    @MethodSource("everyCombination")
    @DisplayName("every combination of the five filters gives the right items, newest first")
    void everyCombinationOfFilters(int mask) {
        boolean keywordOn = (mask & 1) != 0;
        boolean datesOn = (mask & 2) != 0;
        boolean priceOn = (mask & 4) != 0;
        boolean categoryOn = (mask & 8) != 0;
        boolean cityOn = (mask & 16) != 0;

        List<String> expected = new ArrayList<>(ALL_NEWEST_FIRST);
        if (keywordOn) {
            expected.retainAll(List.of(DRILL, SCREWDRIVER));
        }
        if (datesOn) {
            expected.retainAll(List.of(DRILL, TENT, SCREWDRIVER));
        }
        if (priceOn) {
            expected.retainAll(List.of(DRILL, TENT, BIKE));
        }
        if (categoryOn) {
            expected.retainAll(List.of(DRILL, SCREWDRIVER));
        }
        if (cityOn) {
            expected.retainAll(List.of(DRILL, BIKE));
        }

        // A filter that is off is passed as null.
        String keyword = null;
        if (keywordOn) {
            keyword = "trapano";
        }
        LocalDate from = null;
        LocalDate to = null;
        if (datesOn) {
            from = dec(5);
            to = dec(6);
        }
        BigDecimal maxPrice = null;
        if (priceOn) {
            maxPrice = new BigDecimal("15.00");
        }
        Long categoryId = null;
        if (categoryOn) {
            categoryId = diy.getId();
        }
        Long cityId = null;
        if (cityOn) {
            cityId = cassino.getId();
        }

        List<Item> found = items.searchActive(keyword, from, to, maxPrice, categoryId, cityId, BLOCKING);

        assertEquals(expected, titles(found),
                "keyword=" + keywordOn + " dates=" + datesOn + " price=" + priceOn
                        + " category=" + categoryOn + " city=" + cityOn);
    }

    @Test
    @DisplayName("category, city and price together, with owner, category and city already loaded")
    void loadedRelations() {
        List<Item> found = items.searchActive(null, null, null, new BigDecimal("15.00"),
                camping.getId(), frosinone.getId(), BLOCKING);

        assertEquals(List.of(TENT), titles(found));
        assertEquals("Campeggio", found.get(0).getCategory().getName());
        assertEquals("Frosinone (FR)", found.get(0).getCity().toString());
        assertEquals("Mario", found.get(0).getOwner().getFirstName());
    }
}
