package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;

/**
 * The filter query of task #72 on an in-memory H2 database: one test for each
 * way the filters can be combined (user story #8, criteria 3, 4 and 5).
 * The full test suite of the filter is task #73.
 *
 * <p>The data: two categories × two cities, one active item per pair, plus
 * one suspended item that must never come back.
 * <pre>
 *                 Cassino            Frosinone
 *   Fai da te     Trapano            Scala
 *   Campeggio     Tenda              Sacco a pelo
 *                 (Fornello, suspended)
 * </pre>
 */
@DataJpaTest
@DisplayName("ItemRepository: filter by category and city")
class ItemFilterQueryTest {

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

        entityManager.persist(item("Trapano", mario, diy, cassino));
        entityManager.persist(item("Scala", mario, diy, frosinone));
        entityManager.persist(item("Tenda", mario, camping, cassino));
        entityManager.persist(item("Sacco a pelo", mario, camping, frosinone));
        Item stove = item("Fornello", mario, camping, cassino);
        stove.suspend();
        entityManager.persist(stove);

        entityManager.flush();
        // Empty Hibernate's memory: every read below really comes from the database.
        entityManager.clear();
    }

    private static Item item(String title, User owner, Category category, City city) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), owner, category, city);
    }

    /** The titles, sorted, so that the order of publication does not matter here. */
    private static List<String> titles(List<Item> found) {
        return found.stream().map(Item::getTitle).sorted().toList();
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
}
