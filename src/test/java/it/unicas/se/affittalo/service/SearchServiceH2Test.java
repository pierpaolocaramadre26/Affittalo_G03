package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The filter of the list, tested through {@link SearchService} on H2
 * (Taiga task #73, user story #8, criteria 1, 3, 4, 5 and 7).
 *
 * <p>{@code ItemFilterQueryTest} (task #72) already tests the query of the
 * repository. Here the test goes through the service, the class the list
 * screen really calls, with the same {@link Category} and {@link City}
 * objects the ComboBoxes give it.
 *
 * <p>The test data: two categories, three cities, four active items and three
 * suspended ones. Sora has no active item, so it gives "no result".
 * <pre>
 *                 Cassino               Frosinone                Sora
 *   Fai da te     Trapano               Scala
 *                                       (Levigatrice, suspended)
 *   Campeggio     Tenda                 Sacco a pelo
 *                 (Fornello, suspended)                          (Canoa, suspended)
 * </pre>
 *
 * <p>Spring may already have loaded the demo data at startup, so the tables
 * are emptied first. The test transaction is rolled back at the end.
 */
@DataJpaTest
@Import({ SearchService.class, CaricatoreDatiDemo.class, PasswordConfig.class })
@DisplayName("SearchService on H2: the filter of the list (task #73)")
class SearchServiceH2Test {

    private static final Set<String> SUSPENDED = Set.of("Fornello", "Levigatrice", "Canoa");

    @Autowired private SearchService service;
    @Autowired private TestEntityManager entityManager;
    @Autowired private MessageRepository messages;
    @Autowired private ReviewRepository reviews;
    @Autowired private BookingRepository bookings;
    @Autowired private AvailabilityRepository availabilities;
    @Autowired private ItemRepository items;
    @Autowired private UserRepository users;
    @Autowired private CategoryRepository categories;
    @Autowired private CityRepository cities;

    private Category diy;
    private Category camping;
    private City cassino;
    private City frosinone;
    private City sora;

    @BeforeEach
    void testData() {
        emptyDatabase();

        cassino = entityManager.persist(city("Cassino", "41.492000", "13.831000"));
        frosinone = entityManager.persist(city("Frosinone", "41.639600", "13.342600"));
        sora = entityManager.persist(city("Sora", "41.718000", "13.613000"));
        diy = entityManager.persist(new Category("Fai da te"));
        camping = entityManager.persist(new Category("Campeggio"));
        User mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));

        entityManager.persist(item("Trapano", mario, diy, cassino));
        entityManager.persist(item("Scala", mario, diy, frosinone));
        entityManager.persist(item("Tenda", mario, camping, cassino));
        entityManager.persist(item("Sacco a pelo", mario, camping, frosinone));
        entityManager.persist(suspended("Fornello", mario, camping, cassino));
        entityManager.persist(suspended("Levigatrice", mario, diy, frosinone));
        entityManager.persist(suspended("Canoa", mario, camping, sora));

        entityManager.flush();
        // Every read below really comes from the database, not from Hibernate's memory.
        entityManager.clear();
    }

    private void emptyDatabase() {
        // Messages first: they point to the users (task #168, the demo data has some).
        // Then bookings and periods: they point to the items (foreign keys, task #101).
        //Prima le recensioni dei dati dimostrativi: puntano alle prenotazioni
        reviews.deleteAllInBatch();
        messages.deleteAllInBatch();
        bookings.deleteAllInBatch();
        availabilities.deleteAllInBatch();
        items.deleteAllInBatch();
        users.deleteAllInBatch();
        categories.deleteAllInBatch();
        cities.deleteAllInBatch();
    }

    private static City city(String name, String latitude, String longitude) {
        return new City(name, "FR", new BigDecimal(latitude), new BigDecimal(longitude));
    }

    private static Item item(String title, User owner, Category category, City city) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), owner, category, city);
    }

    private static Item suspended(String title, User owner, Category category, City city) {
        Item item = item(title, owner, category, city);
        item.suspend();
        return item;
    }

    /** The titles, sorted: the order of publication does not matter here. */
    private static List<String> titles(List<Item> found) {
        List<String> titles = new ArrayList<>();
        for (Item item : found) {
            titles.add(item.getTitle());
        }
        Collections.sort(titles);
        return titles;
    }

    /** "Fai da te" → the category, empty → null (no filter), as a ComboBox with nothing selected. */
    private Category category(String name) {
        if (name == null) {
            return null;
        }
        return Map.of("Fai da te", diy, "Campeggio", camping).get(name);
    }

    private City city(String name) {
        if (name == null) {
            return null;
        }
        return Map.of("Cassino", cassino, "Frosinone", frosinone, "Sora", sora).get(name);
    }

    @Nested
    @DisplayName("Casi della guida #73")
    class GuideCases {

        @Test
        @DisplayName("nessun filtro: every active listing (criterion 1)")
        void noFilter() {
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"),
                    titles(service.filter(null, null)));
        }

        @Test
        @DisplayName("solo categoria: only that category, in every city (criterion 3)")
        void categoryOnly() {
            List<Item> found = service.filter(diy, null);

            assertEquals(List.of("Scala", "Trapano"), titles(found));
            for (Item item : found) {
                assertEquals("Fai da te", item.getCategory().getName());
            }
        }

        @Test
        @DisplayName("solo città: only that city, in every category (criterion 4)")
        void cityOnly() {
            List<Item> found = service.filter(null, frosinone);

            assertEquals(List.of("Sacco a pelo", "Scala"), titles(found));
            for (Item item : found) {
                assertEquals("Frosinone", item.getCity().getName());
            }
        }

        @Test
        @DisplayName("entrambi: only the listings that satisfy both (criterion 5)")
        void bothFilters() {
            List<Item> found = service.filter(camping, cassino);

            assertEquals(List.of("Tenda"), titles(found));
            assertEquals("Campeggio", found.get(0).getCategory().getName());
            assertEquals("Cassino", found.get(0).getCity().getName());
        }

        @Test
        @DisplayName("nessun risultato: an empty list, not null, for «Nessun annuncio trovato» (criterion 7)")
        void noResult() {
            List<Item> found = service.filter(diy, sora);

            assertTrue(found.isEmpty());
        }
    }

    @Nested
    @DisplayName("Suspended listings")
    class SuspendedListings {

        @ParameterizedTest(name = "categoria «{0}», città «{1}»: no suspended listing")
        @CsvSource({
            ",",
            "Fai da te,",
            "Campeggio,",
            ",Cassino",
            ",Frosinone",
            ",Sora",
            "Fai da te,Cassino",
            "Fai da te,Frosinone",
            "Campeggio,Cassino",
            "Campeggio,Frosinone",
            "Campeggio,Sora",
        })
        void neverShown(String categoryName, String cityName) {
            for (Item item : service.filter(category(categoryName), city(cityName))) {
                assertTrue(item.isActive(), item.getTitle() + " is suspended but was returned");
                assertFalse(SUSPENDED.contains(item.getTitle()), item.getTitle());
            }
        }

        @Test
        @DisplayName("a filter whose only listing is suspended gives an empty list")
        void onlySuspendedGivesNoResult() {
            assertTrue(service.filter(camping, sora).isEmpty());
            assertTrue(service.filter(null, sora).isEmpty());
        }

        @Test
        @DisplayName("a reactivated listing comes back in the list")
        void reactivatedComesBack() {
            Item canoe = null;
            for (Item item : items.findAll()) {
                if (item.getTitle().equals("Canoa")) {
                    canoe = item;
                }
            }
            assertNotNull(canoe, "«Canoa» is not in the database");
            canoe.reactivate();
            entityManager.flush();
            entityManager.clear();

            assertEquals(List.of("Canoa"), titles(service.filter(null, sora)));
        }
    }

    @Nested
    @DisplayName("Demo data (201 listings)")
    class DemoData {

        @Autowired private CaricatoreDatiDemo loader;

        private List<Item> all;

        @BeforeEach
        void loadDemoData() {
            emptyDatabase();
            assertTrue(loader.load());
            entityManager.clear();
            all = service.filter(null, null);
        }

        @Test
        @DisplayName("no filter: every listing of the demo data")
        void noFilterGivesEverything() {
            assertTrue(all.size() >= 200, "listings: " + all.size());
        }

        @Test
        @DisplayName("each category gives only its listings, and together they give every listing")
        void everyCategory() {
            int total = 0;
            for (Category category : categories.findAll()) {
                List<Item> found = service.filter(category, null);
                for (Item item : found) {
                    assertEquals(category.getId(), item.getCategory().getId(), item.getTitle());
                }
                total += found.size();
            }
            assertEquals(all.size(), total);
        }

        @Test
        @DisplayName("each city gives only its listings, and together they give every listing")
        void everyCity() {
            int total = 0;
            for (City city : cities.findAll()) {
                List<Item> found = service.filter(null, city);
                for (Item item : found) {
                    assertEquals(city.getId(), item.getCity().getId(), item.getTitle());
                }
                total += found.size();
            }
            assertEquals(all.size(), total);
        }

        @Test
        @DisplayName("both filters give exactly the listings common to the two single filters")
        void bothFiltersAreTheIntersection() {
            for (Category category : categories.findAll()) {
                Set<Long> ofCategory = ids(service.filter(category, null));
                for (City city : cities.findAll()) {
                    Set<Long> expected = new HashSet<>(ids(service.filter(null, city)));
                    expected.retainAll(ofCategory);

                    assertEquals(expected, ids(service.filter(category, city)), category + " / " + city);
                }
            }
        }

        private static Set<Long> ids(List<Item> found) {
            Set<Long> ids = new HashSet<>();
            for (Item item : found) {
                ids.add(item.getId());
            }
            return ids;
        }
    }
}
