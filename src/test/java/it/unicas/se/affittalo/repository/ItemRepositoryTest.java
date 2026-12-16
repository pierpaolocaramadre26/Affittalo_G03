package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.ArrayList;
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
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;

/** ItemRepository and CategoryRepository on an in-memory H2 database. */
@DataJpaTest
@DisplayName("ItemRepository on H2")
class ItemRepositoryTest {

    @Autowired
    private ItemRepository items;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;
    private Category diy;
    private City cassino;

    @BeforeEach
    void setUp() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
    }

    private Item item(String title) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino);
    }

    @Test
    @DisplayName("only ACTIVE items are listed, with owner, category and city already loaded")
    void onlyActiveItems() {
        items.save(item("Trapano"));
        Item tent = item("Tenda");
        tent.suspend();
        items.save(tent);
        entityManager.flush();
        // Empty Hibernate's memory: the next read really comes from the database.
        entityManager.clear();

        List<Item> active = items.findByStatusOrderByPublishedAtDesc(ItemStatus.ACTIVE);

        assertEquals(1, active.size());
        assertEquals("Trapano", active.get(0).getTitle());
        assertEquals("Mario", active.get(0).getOwner().getFirstName());
        assertEquals("Fai da te", active.get(0).getCategory().getName());
        assertEquals("Cassino (FR)", active.get(0).getCity().toString());
    }

    @Test
    @DisplayName("lists the items of one owner")
    void itemsOfOneOwner() {
        items.save(item("Trapano"));
        items.save(item("Scala"));

        assertEquals(2, items.findByOwnerIdOrderByPublishedAtDesc(mario.getId()).size());
    }

    @Test
    @DisplayName("lists the categories in alphabetical order and finds one ignoring case")
    void categories() {
        categories.save(new Category("Campeggio"));

        List<String> names = new ArrayList<>();
        for (Category category : categories.findAllByOrderByNameAsc()) {
            names.add(category.getName());
        }
        assertEquals(List.of("Campeggio", "Fai da te"), names);
        assertEquals(diy.getId(), categories.findByNameIgnoreCase("FAI DA TE").orElseThrow().getId());
    }
}
