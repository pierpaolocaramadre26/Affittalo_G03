package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;

import jakarta.persistence.EntityManagerFactory;

/**
 * The covers of the list, read through {@link SearchService} on H2
 * (Taiga task #142, user story #141, criteria 2, 7 and 8).
 *
 * <p>Done when "a test on H2 with 3 listings (two with photos) returns the
 * 2 right thumbnails with a single query": see {@link #twoCoversOutOfThree()}.
 *
 * <h2>How the queries are counted</h2>
 * <p>The property {@code hibernate.generate_statistics} (set below, only for
 * this test class) makes Hibernate count what it does. Before calling the
 * service the counters are reset; afterwards:
 * <ul>
 *   <li>{@code getPrepareStatementCount()} is the number of SQL statements
 *       sent to the database: it must be 1, whatever the number of cards;</li>
 *   <li>{@code getEntityLoadCount()} is the number of entities built from the
 *       database: it must be 0, because the query builds {@code ItemThumbnail}
 *       records and never an {@link ItemPhoto} with its 5 MB original.</li>
 * </ul>
 *
 * <p>The test data:
 * <pre>
 *   Trapano   2 photos: cover (position 0) and a second one (position 1)
 *   Tenda     1 photo:  cover only
 *   Martello  no photo  (saved before photos became required)
 * </pre>
 * Every photo has different bytes for the original, the thumbnail and each
 * position: if the service returned the wrong one, the comparison would fail.
 *
 * <p>{@code @DataJpaTest} rolls back the transaction after each test.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(SearchService.class)
@DisplayName("SearchService on H2: the covers of the list (task #142)")
class SearchServiceCoversH2Test {

    // Recognisable bytes: the first number says what they are.
    private static final byte[] DRILL_ORIGINAL = {10, 0, 0};
    private static final byte[] DRILL_COVER = {11, 0, 0};
    private static final byte[] DRILL_SECOND = {12, 0, 0};
    private static final byte[] TENT_ORIGINAL = {20, 0, 0};
    private static final byte[] TENT_COVER = {21, 0, 0};

    @Autowired private SearchService service;
    @Autowired private TestEntityManager entityManager;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private User mario;
    private Category diy;
    private City cassino;

    private Item drill;
    private Item tent;
    private Item hammer;

    @BeforeEach
    void testData() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));

        drill = entityManager.persist(item("Trapano"));
        tent = entityManager.persist(item("Tenda"));
        hammer = entityManager.persist(item("Martello"));

        entityManager.persist(new ItemPhoto(drill, 0, ItemPhoto.JPEG, DRILL_ORIGINAL, DRILL_COVER));
        entityManager.persist(new ItemPhoto(drill, 1, ItemPhoto.JPEG, DRILL_ORIGINAL, DRILL_SECOND));
        entityManager.persist(new ItemPhoto(tent, 0, ItemPhoto.PNG, TENT_ORIGINAL, TENT_COVER));
        // Martello: no photo on purpose.

        flushAndClear();
    }

    private Item item(String title) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino);
    }

    /** Writes the pending INSERTs and empties Hibernate's memory: the next read really hits the database. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    /** Hibernate's counters, reset to zero: what is counted from now on is only the call under test. */
    private Statistics freshStatistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }

    @Test
    @DisplayName("3 listings, 2 with photos: the 2 right cover thumbnails, with a single query")
    void twoCoversOutOfThree() {
        Statistics statistics = freshStatistics();

        Map<Long, byte[]> covers = service.coverThumbnails(List.of(drill, tent, hammer));

        // One SQL statement for the three cards, and no ItemPhoto entity built.
        assertEquals(1, statistics.getPrepareStatementCount(), "the covers must be read with one query");
        assertEquals(0, statistics.getEntityLoadCount(), "the original photos must never be read");

        // Two covers: the thumbnails in position 0, not the originals and not the second photo.
        assertEquals(2, covers.size());
        assertArrayEquals(DRILL_COVER, covers.get(drill.getId()));
        assertArrayEquals(TENT_COVER, covers.get(tent.getId()));
        // Criterion 7: Martello has no photo, so it is not in the map → placeholder.
        assertFalse(covers.containsKey(hammer.getId()));
        assertNull(covers.get(hammer.getId()));
    }

    @Test
    @DisplayName("criterion 8: 200 listings with a photo each are still read with a single query")
    void twoHundredListingsOneQuery() {
        // 197 more listings: with the three of testData() they are 200, as in the demo data.
        List<Item> shown = new ArrayList<>(List.of(drill, tent, hammer));
        for (int i = 0; i < 197; i++) {
            Item item = entityManager.persist(item("Oggetto " + i));
            entityManager.persist(new ItemPhoto(item, 0, ItemPhoto.JPEG, new byte[] {1}, new byte[] {2}));
            shown.add(item);
        }
        flushAndClear();
        Statistics statistics = freshStatistics();

        Map<Long, byte[]> covers = service.coverThumbnails(shown);

        // 199 covers (only Martello has none) and still one query, not 200.
        assertEquals(199, covers.size());
        assertEquals(1, statistics.getPrepareStatementCount());
    }

    @Test
    @DisplayName("only listings without photos: an empty map, the cards all show the placeholder")
    void noPhotosEmptyMap() {
        Map<Long, byte[]> covers = service.coverThumbnails(List.of(hammer));

        assertEquals(Map.of(), covers);
    }
}
