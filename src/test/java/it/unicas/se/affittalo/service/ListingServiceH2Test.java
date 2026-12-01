package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Publication on a real H2 database (Taiga task #68, criterion 8).
 *
 * <p>{@code @DataJpaTest} normally runs every test in a transaction that is
 * rolled back at the end. Here it is switched off with
 * {@code Propagation.NOT_SUPPORTED}: the transaction of {@link ListingService}
 * must really commit, otherwise we could not prove that the listing is in the
 * database when {@code publish} returns. So {@link #cleanUp()} deletes the rows
 * by hand.
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Publication on H2")
class ListingServiceH2Test {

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

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        User mario = users.save(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        auth.signIn(mario);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign keys.
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("publish commits: the listing is read back with owner, category and city")
    void publishedListingIsInTheDatabase() throws ListingException {
        Item published = listings.publish(new PublishRequest("Trapano Bosch", "800 W", diy, cassino,
                new BigDecimal("8.50"), BigDecimal.ZERO));

        assertNotNull(published.getId());
        // A new read from the database, with the query used by the list screen.
        Item reread = items.findByOwnerIdOrderByPublishedAtDesc(published.getOwner().getId()).get(0);
        assertEquals("Trapano Bosch", reread.getTitle());
        assertEquals("Mario", reread.getOwner().getFirstName());
        assertEquals("Fai da te", reread.getCategory().getName());
        assertEquals("Cassino", reread.getCity().getName());
        assertEquals(0, new BigDecimal("8.50").compareTo(reread.getPricePerDay()));
        assertEquals(0, reread.getDeposit().signum());
    }

    @Test
    @DisplayName("a category that does not exist is refused and nothing is saved")
    void unknownCategoryLeavesNothing() {
        Category deleted = new Category("Cancellata");
        ReflectionTestUtils.setField(deleted, "id", 9999L);

        assertThrows(InvalidListingDataException.class, () -> listings.publish(
                new PublishRequest("Trapano", null, deleted, cassino, BigDecimal.TEN, BigDecimal.ZERO)));
        assertEquals(0, items.count());
    }
}
