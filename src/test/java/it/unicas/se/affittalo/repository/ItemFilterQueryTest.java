package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.InvalidSearchException.Field;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.SearchFilters;
import it.unicas.se.affittalo.service.SearchService;

/**
 * The filter query of task #72 on an in-memory H2 database: one test for each
 * way the filters can be combined (user story #8, criteria 3, 4 and 5).
 * The full test suite of the filter is task #73.
 *
 * <p>Since task #111 (user story #9) the same data also has descriptions,
 * different prices, availabilities and bookings, and the class checks the
 * search by keyword, dates and maximum price on a real database (see the
 * nested class {@link Search}).
 *
 * <p>The data: two categories × two cities, one active item per pair, plus
 * one suspended item that must never come back.
 * <pre>
 *                 Cassino            Frosinone
 *   Fai da te     Trapano            Scala
 *   Campeggio     Tenda              Sacco a pelo
 *                 (Fornello, suspended)
 * </pre>
 *
 * <p>What task #111 adds (December 2026, both dates of a period included):
 * <pre>
 *   item           price  description                            available   bookings
 *   Trapano         8.50  Avvitatore a batteria con due punte    1-31        CONFIRMED 10-12
 *   Scala          12.00  Scala in alluminio, cinque gradini     1-20        PENDING 10-12
 *   Tenda          15.00  Quattro posti, con zanzariera          5-15        none
 *   Sacco a pelo    6.00  Caldo, sta comodo nella tenda          1-31        none
 *   Fornello        4.00  (suspended)                            1-31        none
 * </pre>
 */
@DataJpaTest
@Import(SearchService.class)
@DisplayName("ItemRepository: filter by category and city")
class ItemFilterQueryTest {

    @Autowired
    private ItemRepository items;

    @Autowired
    private SearchService service;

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

        Item drill = entityManager.persist(item("Trapano", "Avvitatore a batteria con due punte", "8.50",
                mario, diy, cassino));
        period(drill, 1, 31);
        booking(drill, luca, 10, 12, BookingStatus.CONFIRMED);

        Item ladder = entityManager.persist(item("Scala", "Scala in alluminio, cinque gradini", "12.00",
                mario, diy, frosinone));
        period(ladder, 1, 20);
        booking(ladder, luca, 10, 12, BookingStatus.PENDING);

        Item tent = entityManager.persist(item("Tenda", "Quattro posti, con zanzariera", "15.00",
                mario, camping, cassino));
        period(tent, 5, 15);

        Item sleepingBag = entityManager.persist(item("Sacco a pelo", "Caldo, sta comodo nella tenda", "6.00",
                mario, camping, frosinone));
        period(sleepingBag, 1, 31);

        Item stove = item("Fornello", "Fornello da campo a gas", "4.00", mario, camping, cassino);
        stove.suspend();
        entityManager.persist(stove);
        period(stove, 1, 31);

        entityManager.flush();
        // Empty Hibernate's memory: every read below really comes from the database.
        entityManager.clear();
    }

    private static Item item(String title, String description, String price,
                             User owner, Category category, City city) {
        return new Item(title, description, new BigDecimal(price), new BigDecimal("30.00"), owner, category, city);
    }

    private static LocalDate dec(int day) {
        return LocalDate.of(2026, 12, day);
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

    /** The titles, sorted, so that the order of publication does not matter here. */
    private static List<String> titles(List<Item> found) {
        List<String> titles = new ArrayList<>();
        for (Item item : found) {
            titles.add(item.getTitle());
        }
        Collections.sort(titles);
        return titles;
    }

    @Test
    @DisplayName("no filter: every active item, never the suspended one")
    void noFilter() {
        assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"),
                titles(items.findActiveByCategoryAndCity(null, null)));
    }

    @Test
    @DisplayName("«Categoria» only: the active items of that category, in every city")
    void categoryOnly() {
        assertEquals(List.of("Sacco a pelo", "Tenda"),
                titles(items.findActiveByCategoryAndCity(camping.getId(), null)));
    }

    @Test
    @DisplayName("«Città» only: the active items of that city, in every category")
    void cityOnly() {
        assertEquals(List.of("Tenda", "Trapano"),
                titles(items.findActiveByCategoryAndCity(null, cassino.getId())));
    }

    @Test
    @DisplayName("both filters: only the items that satisfy both, with city and category loaded")
    void bothFilters() {
        List<Item> found = items.findActiveByCategoryAndCity(diy.getId(), frosinone.getId());

        assertEquals(List.of("Scala"), titles(found));
        assertEquals("Fai da te", found.get(0).getCategory().getName());
        assertEquals("Frosinone (FR)", found.get(0).getCity().toString());
    }

    @Test
    @DisplayName("no match: an empty list, not null")
    void noMatch() {
        City sora = entityManager.persist(
                new City("Sora", "FR", new BigDecimal("41.718000"), new BigDecimal("13.613000")));

        assertTrue(items.findActiveByCategoryAndCity(diy.getId(), sora.getId()).isEmpty());
    }

    /**
     * The cases of task #111, through {@link SearchService#search}: the method
     * the list screen calls, here with the real repositories on H2 instead of
     * mocks ({@code SearchServiceTest} checks the same cases with mocks).
     *
     * <p>Every valid search is also asked to the single query of task #109,
     * {@link ItemRepository#searchActive}: the two ways must give the same
     * items, otherwise the test fails and says which.
     */
    @Nested
    @DisplayName("search by keyword, dates and maximum price (task #111)")
    class Search {

        /** Runs the search in both ways and returns the titles, sorted. */
        private List<String> search(String keyword, LocalDate from, LocalDate to, String maxPrice,
                                    Category category, City city) throws InvalidSearchException {
            BigDecimal max = amount(maxPrice);
            List<String> byService = titles(service.search(new SearchFilters(keyword, from, to, null, max, category, city)));

            // The query wants the keyword already trimmed and in lower case, null if blank.
            String lower = null;
            if (keyword != null && !keyword.isBlank()) {
                lower = keyword.trim().toLowerCase(Locale.ITALIAN);
            }
            // The query works with ids; null means "no filter".
            Long categoryId = null;
            if (category != null) {
                categoryId = category.getId();
            }
            Long cityId = null;
            if (city != null) {
                cityId = city.getId();
            }
            List<String> byQuery = titles(items.searchActive(lower, from, to, max, categoryId, cityId,
                    BookingService.BLOCKING_STATUSES));
            assertEquals(byService, byQuery, "SearchService.search and ItemRepository.searchActive disagree");

            return byService;
        }

        private List<String> keyword(String keyword) throws InvalidSearchException {
            return search(keyword, null, null, null, null, null);
        }

        private List<String> between(int fromDay, int toDay) throws InvalidSearchException {
            return search(null, dec(fromDay), dec(toDay), null, null, null);
        }

        @Test
        @DisplayName("word in the title")
        void wordInTitle() throws InvalidSearchException {
            assertEquals(List.of("Scala"), keyword("scala"));
            // A piece of a word is enough.
            assertEquals(List.of("Trapano"), keyword("trap"));
        }

        @Test
        @DisplayName("word in the description")
        void wordInDescription() throws InvalidSearchException {
            assertEquals(List.of("Scala"), keyword("alluminio"));
            // «tenda» is the title of Tenda and in the description of Sacco a pelo.
            assertEquals(List.of("Sacco a pelo", "Tenda"), keyword("tenda"));
        }

        @Test
        @DisplayName("different capital letters: same result")
        void differentCase() throws InvalidSearchException {
            assertEquals(List.of("Trapano"), keyword("TRAPANO"));
            assertEquals(List.of("Trapano"), keyword("tRaPaNo"));
            assertEquals(List.of("Trapano"), keyword("BATTERIA"));
        }

        @Test
        @DisplayName("dates covered by one period: found, the ends of the period included")
        void datesCoveredByPeriod() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"), between(6, 9));
            // Tenda is available exactly 5-15.
            assertTrue(between(5, 15).contains("Tenda"));
        }

        @Test
        @DisplayName("dates covered only in part: not found")
        void datesCoveredInPart() throws InvalidSearchException {
            // Tenda is available 5-15: 14-16 goes one day past the end, 4-6 starts one day before.
            assertEquals(List.of("Sacco a pelo", "Scala", "Trapano"), between(14, 16));
            assertEquals(List.of("Sacco a pelo", "Scala", "Trapano"), between(4, 6));
            // Scala ends on the 20th: 18-25 is covered only in part.
            assertTrue(!between(18, 25).contains("Scala"));
        }

        @Test
        @DisplayName("item with a confirmed booking on those dates: not found")
        void confirmedBookingExcludes() throws InvalidSearchException {
            // Trapano is booked 10-12 (CONFIRMED).
            assertTrue(!between(10, 12).contains("Trapano"));
            // One day in common is enough: 12-14 shares the 12th.
            assertTrue(!between(12, 14).contains("Trapano"));
            // From the day after the end it is free again.
            assertTrue(between(13, 14).contains("Trapano"));
        }

        @Test
        @DisplayName("booking only «In attesa»: still found")
        void pendingBookingIncluded() throws InvalidSearchException {
            // Scala has a PENDING booking 10-12: it does not block.
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda"), between(10, 12));
        }

        @Test
        @DisplayName("maximum price: the limit itself included")
        void maxPrice() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Trapano"), search(null, null, null, "8.50", null, null));
            assertEquals(List.of("Sacco a pelo"), search(null, null, null, "8.49", null, null));
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"),
                    search(null, null, null, "100", null, null));
        }

        @Test
        @DisplayName("together with «Categoria» and «Città»")
        void withCategoryAndCity() throws InvalidSearchException {
            // «tenda» finds Tenda and Sacco a pelo; only Sacco a pelo is in Frosinone.
            assertEquals(List.of("Sacco a pelo"), search("tenda", null, null, null, camping, frosinone));
            // Fai da te in Cassino, up to 10 euro: only Trapano, free 13-14 but booked 10-12.
            assertEquals(List.of("Trapano"), search(null, dec(13), dec(14), "10", diy, cassino));
            assertEquals(List.of(), search(null, dec(10), dec(12), "10", diy, cassino));
            // Every filter on at once.
            assertEquals(List.of("Scala"), search("alluminio", dec(10), dec(12), "12", diy, frosinone));
        }

        @Test
        @DisplayName("dates inverted: «Intervallo di date non valido», on the «Al» field")
        void invertedDates() {
            InvalidSearchException error = assertThrows(InvalidSearchException.class,
                    () -> service.search(new SearchFilters(null, dec(12), dec(10), null, null, null, null)));

            assertEquals(Field.TO, error.getField());
            assertEquals("Intervallo di date non valido", error.getMessage());
        }

        @Test
        @DisplayName("only one date: «Indica entrambe le date», on the empty field")
        void onlyOneDate() {
            InvalidSearchException onlyFrom = assertThrows(InvalidSearchException.class,
                    () -> service.search(new SearchFilters(null, dec(10), null, null, null, null, null)));
            assertEquals(Field.TO, onlyFrom.getField());
            assertEquals("Indica entrambe le date", onlyFrom.getMessage());

            InvalidSearchException onlyTo = assertThrows(InvalidSearchException.class,
                    () -> service.search(new SearchFilters(null, null, dec(10), null, null, null, null)));
            assertEquals(Field.FROM, onlyTo.getField());
            assertEquals("Indica entrambe le date", onlyTo.getMessage());
        }

        @Test
        @DisplayName("the same day as «Dal» and «Al»: a valid one-day rental")
        void oneDayRental() throws InvalidSearchException {
            // The 11th: Trapano is booked (CONFIRMED), Scala only PENDING.
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda"), between(11, 11));
            // The 15th is the last day of Tenda.
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"), between(15, 15));
        }
    }

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
