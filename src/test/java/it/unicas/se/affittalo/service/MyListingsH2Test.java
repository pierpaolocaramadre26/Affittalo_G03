package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * «I miei annunci» on a real H2 database (Taiga task #170, user story #156,
 * criterion 4).
 *
 * <p>The query is written by Spring Data from the name of the method, so a
 * mock would prove nothing: only a real database shows that the filter on the
 * owner, the exclusion of DELETED and the order by date really work.
 *
 * <p>Here {@code @DataJpaTest} keeps its usual behaviour: every test runs in a
 * transaction that is rolled back at the end, so no clean-up is needed.
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@DisplayName("ListingService.myListings on H2 (task #170)")
class MyListingsH2Test {

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private ListingService listings;

    @Autowired
    private AuthService auth;

    @Autowired
    private ItemRepository items;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    private City cassino;
    private Category diy;
    private User mario;
    private User luca;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        luca = users.save(new User("Luca", "Verdi", "luca@example.com", HASH, cassino));
    }

    @Test
    @DisplayName("only the items of the logged-in user, the most recent first")
    void onlyMyItemsNewestFirst() throws NotLoggedInException {
        // Published in a different order from the dates, so that the order of
        // the result can only come from "order by published_at desc".
        Item drill = save("Trapano", mario, 20);
        Item tent = save("Tenda", mario, 10);
        Item ladder = save("Scala", mario, 30);
        save("Bicicletta di Luca", luca, 5);
        auth.signIn(mario);

        List<Item> mine = listings.myListings();

        // Tenda (10 days ago), Trapano (20), Scala (30); Luca's bicycle is not there.
        assertEquals(List.of(tent.getId(), drill.getId(), ladder.getId()), ids(mine));
    }

    @Test
    @DisplayName("deleted items are left out, suspended ones are still listed")
    void deletedLeftOut() throws NotLoggedInException {
        Item drill = save("Trapano", mario, 20);
        Item tent = save("Tenda", mario, 10);
        Item ladder = save("Scala", mario, 5);
        tent.suspend();
        // Item.delete() arrives with the task of the data model: until then
        // the status is written directly, as the database would hold it.
        ReflectionTestUtils.setField(ladder, "status", ItemStatus.DELETED);
        items.saveAndFlush(tent);
        items.saveAndFlush(ladder);
        auth.signIn(mario);

        assertEquals(List.of(tent.getId(), drill.getId()), ids(listings.myListings()));
    }

    @Test
    @DisplayName("nothing published: empty list (the screen shows «Non hai ancora pubblicato annunci»)")
    void nothingPublished() throws NotLoggedInException {
        save("Bicicletta di Luca", luca, 5);
        auth.signIn(mario);

        assertTrue(listings.myListings().isEmpty());
    }

    @Test
    @DisplayName("nobody logged in: NotLoggedInException")
    void notLoggedIn() {
        save("Trapano", mario, 10);
        auth.logout();

        assertThrows(NotLoggedInException.class, () -> listings.myListings());
    }

    /**
     * Saves an ACTIVE item of {@code owner} published {@code daysAgo} days ago.
     * The constructor always sets "now", so the date is moved back by hand.
     */
    private Item save(String title, User owner, int daysAgo) {
        Item item = new Item(title, null, new BigDecimal("8.50"), BigDecimal.ZERO, owner, diy, cassino);
        ReflectionTestUtils.setField(item, "publishedAt", LocalDateTime.now().minusDays(daysAgo));
        return items.saveAndFlush(item);
    }

    /** The ids, in the same order: comparing ids keeps the failure messages short. */
    private static List<Long> ids(List<Item> found) {
        return found.stream().map(Item::getId).toList();
    }
}
