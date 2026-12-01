package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The demo data loader on H2 (user story #90). Basic checks; the full test of
 * the second launch is task #93.
 *
 * <p>Spring may already have run the loader at startup, so each test first
 * empties the tables: every test starts from a new, empty database. The test
 * transaction is rolled back at the end, as always with {@code @DataJpaTest}.
 */
@DataJpaTest
@Import({ CaricatoreDatiDemo.class, PasswordConfig.class })
@DisplayName("Demo data loader on H2")
class CaricatoreDatiDemoTest {

    @Autowired private CaricatoreDatiDemo loader;
    @Autowired private CityRepository cities;
    @Autowired private CategoryRepository categories;
    @Autowired private UserRepository users;
    @Autowired private ItemRepository items;
    @Autowired private PasswordEncoder encoder;

    @BeforeEach
    void emptyDatabase() {
        items.deleteAllInBatch();
        users.deleteAllInBatch();
        categories.deleteAllInBatch();
        cities.deleteAllInBatch();
    }

    @Test
    @DisplayName("an empty database gets at least 200 items, 8 categories, 10 users, 50 cities, in under 10 s")
    void loadsTheRequiredQuantities() {
        long start = System.nanoTime();
        assertTrue(loader.load());
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertTrue(items.count() >= 200, "items: " + items.count());
        assertEquals(8, categories.count());
        assertEquals(10, users.count());
        assertEquals(50, cities.count());
        assertTrue(elapsed.toSeconds() < 10, "load took " + elapsed.toMillis() + " ms");
    }

    @Test
    @DisplayName("the second load does nothing: no duplicates")
    void secondLoadDoesNotDuplicate() {
        assertTrue(loader.load());
        long itemCount = items.count();

        assertFalse(loader.load());

        assertEquals(itemCount, items.count());
        assertEquals(8, categories.count());
        assertEquals(10, users.count());
        assertEquals(50, cities.count());
    }

    @Test
    @DisplayName("demo passwords are BCrypt hashes of the documented password")
    void passwordsAreHashed() {
        loader.load();
        for (User user : users.findAll()) {
            assertNotEquals(CaricatoreDatiDemo.DEMO_PASSWORD, user.getPasswordHash());
            assertTrue(user.getPasswordHash().startsWith("$2"), user.getEmail());
            assertTrue(encoder.matches(CaricatoreDatiDemo.DEMO_PASSWORD, user.getPasswordHash()), user.getEmail());
        }
    }

    @Test
    @DisplayName("every item is in a city with coordinates inside Italy")
    void everyItemHasARealCity() {
        loader.load();
        for (Item item : items.findAll()) {
            City city = item.getCity();
            assertTrue(between(city.getLatitude(), "35.4", "47.1"), city + " latitude " + city.getLatitude());
            assertTrue(between(city.getLongitude(), "6.6", "18.6"), city + " longitude " + city.getLongitude());
        }
    }

    private static boolean between(BigDecimal value, String min, String max) {
        return value.compareTo(new BigDecimal(min)) >= 0 && value.compareTo(new BigDecimal(max)) <= 0;
    }
}
