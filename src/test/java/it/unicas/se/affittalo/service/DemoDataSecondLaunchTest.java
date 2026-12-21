package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * No duplicates at the second launch (Taiga task #93, user story #90,
 * criteria 2 and 4).
 *
 * <p>Unlike {@link CaricatoreDatiDemoTest}, which calls {@code load()} twice
 * inside one test transaction, here the whole application is really started
 * twice, through {@link PersistenceBootstrap} as the GUI does. Spring runs
 * {@link CaricatoreDatiDemo} by itself at each start, commits, and is closed
 * before the next start.
 *
 * <h2>Why the data survives between the two launches</h2>
 * <p>Every test gets its own H2 database in memory, with a random name.
 * {@code DB_CLOSE_DELAY=-1} keeps it alive until the JVM ends, even after
 * Spring has closed its connections, and {@code ddl-auto=update} makes
 * Hibernate keep the tables instead of dropping them ({@code create-drop} is
 * the default of the "h2" profile). So the second start finds the database
 * exactly as the first one left it, like MySQL in Docker would.
 */
@DisplayName("Demo data: no duplicates at the second launch")
class DemoDataSecondLaunchTest {

    private String[] args;
    private PersistenceBootstrap app;

    @BeforeEach
    void newDatabase() {
        String url = "jdbc:h2:mem:second-launch-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        args = new String[] {
            "--spring.profiles.active=h2",
            "--spring.datasource.url=" + url,
            "--spring.jpa.hibernate.ddl-auto=update",
        };
    }

    @AfterEach
    void closeApp() {
        if (app != null) {
            app.stop();
        }
    }

    @Test
    @DisplayName("the second launch leaves the counts and the rows unchanged, photos included")
    void secondLaunchDoesNotDuplicate() {
        app = PersistenceBootstrap.start(args);
        Counts first = Counts.of(app);
        Set<Long> firstItemIds = itemIds(app);
        Set<Long> firstPhotoIds = photoIds(app);
        app.stop();

        // The first launch really loaded the data: otherwise the comparison
        // below would pass trivially with 0 = 0.
        assertTrue(first.items() >= 200, "items after the first launch: " + first.items());
        assertEquals(11, first.users());
        assertTrue(first.availabilities() > 0, "no periods after the first launch");
        assertTrue(first.bookings() >= 5, "bookings after the first launch: " + first.bookings());
        // Every item has at least one photo (task #140).
        assertTrue(first.photos() >= first.items(), "photos after the first launch: " + first.photos());
        // The chats between demo users (task #168).
        assertTrue(first.messages() > 0, "no messages after the first launch");

        app = PersistenceBootstrap.start(args);
        Counts second = Counts.of(app);

        assertEquals(first, second);
        // Same rows, not deleted and inserted again with new ids.
        assertEquals(firstItemIds, itemIds(app));
        assertEquals(firstPhotoIds, photoIds(app));
    }

    @Test
    @DisplayName("after two launches the passwords are still BCrypt hashes, never the plain password")
    void passwordsAreNotPlainAfterTwoLaunches() {
        app = PersistenceBootstrap.start(args);
        app.stop();
        app = PersistenceBootstrap.start(args);

        PasswordEncoder encoder = app.service(PasswordEncoder.class);
        List<User> users = app.service(UserRepository.class).findAll();
        Set<String> hashes = new HashSet<>();
        for (User user : users) {
            String hash = user.getPasswordHash();
            assertNotEquals(CaricatoreDatiDemo.DEMO_PASSWORD, hash, user.getEmail());
            assertTrue(hash.startsWith("$2"), user.getEmail() + " is not a BCrypt hash");
            assertTrue(encoder.matches(CaricatoreDatiDemo.DEMO_PASSWORD, hash), user.getEmail());
            hashes.add(hash);
        }
        // BCrypt adds a random salt: ten users, ten different hashes.
        assertEquals(users.size(), hashes.size());
    }

    @Test
    @DisplayName("a database that already has users is left alone, even if it has no items")
    void loaderOnlyLooksAtTheUsersTable() {
        app = PersistenceBootstrap.start(args);
        // Bookings, periods and photos first: they point to the items (foreign keys, tasks #101 and #140).
        //Prima le recensioni: puntano alle prenotazioni
        app.service(ReviewRepository.class).deleteAllInBatch();
        app.service(BookingRepository.class).deleteAllInBatch();
        app.service(ItemPhotoRepository.class).deleteAllInBatch();
        app.service(AvailabilityRepository.class).deleteAllInBatch();
        app.service(ItemRepository.class).deleteAllInBatch();
        app.stop();

        app = PersistenceBootstrap.start(args);

        // The rule of task #92: users present means "not a new database".
        assertEquals(0, app.service(ItemRepository.class).count());
        assertEquals(11, app.service(UserRepository.class).count());
    }

    private static Set<Long> itemIds(PersistenceBootstrap app) {
        Set<Long> ids = new HashSet<>();
        for (Item item : app.service(ItemRepository.class).findAll()) {
            ids.add(item.getId());
        }
        return ids;
    }

    /** The ids of the photos (task #140): the second launch must not add or replace any. */
    private static Set<Long> photoIds(PersistenceBootstrap app) {
        Set<Long> ids = new HashSet<>();
        for (ItemPhoto photo : app.service(ItemPhotoRepository.class).findAll()) {
            ids.add(photo.getId());
        }
        return ids;
    }

    /**
     * The four counts the guide asks to compare, plus periods and bookings
     * (task #101), photos (task #140) and messages (task #168). A record gives
     * equals and a readable toString.
     */
    private record Counts(long cities, long categories, long users, long items,
                          long availabilities, long bookings, long photos, long messages) {

        static Counts of(PersistenceBootstrap app) {
            return new Counts(
                    app.service(CityRepository.class).count(),
                    app.service(CategoryRepository.class).count(),
                    app.service(UserRepository.class).count(),
                    app.service(ItemRepository.class).count(),
                    app.service(AvailabilityRepository.class).count(),
                    app.service(BookingRepository.class).count(),
                    app.service(ItemPhotoRepository.class).count(),
                    app.service(MessageRepository.class).count());
        }
    }
}
