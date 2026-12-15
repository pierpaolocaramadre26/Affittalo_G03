package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;

@DataJpaTest
@DisplayName("ItemRepository: active items of one owner (task #183)")
class OwnerActiveItemsQueryTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private ItemRepository items;

    @Autowired
    private TestEntityManager entityManager;

    private City cassino;
    private Category diy;
    private User mario;
    private User laura;

    @BeforeEach
    void setUp() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        laura = entityManager.persist(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
    }

    @Test
    @DisplayName("only the ACTIVE items of that owner, the most recent first")
    void onlyActiveItemsOfTheOwnerNewestFirst() {
        save("Trapano", mario, LocalDateTime.of(2026, 11, 1, 10, 0));
        save("Scala", mario, LocalDateTime.of(2026, 12, 1, 10, 0));
        Item tent = item("Tenda", mario, LocalDateTime.of(2026, 12, 5, 10, 0));
        tent.suspend();
        items.save(tent);
        save("Bicicletta", laura, LocalDateTime.of(2026, 12, 8, 10, 0));
        entityManager.flush();
        entityManager.clear();

        List<Item> active = items.findByOwnerIdAndStatusOrderByPublishedAtDesc(mario.getId(), ItemStatus.ACTIVE);

        assertEquals(2, active.size());
        assertEquals("Scala", active.get(0).getTitle());
        assertEquals("Trapano", active.get(1).getTitle());
        assertEquals("Cassino (FR)", active.get(0).getCity().toString());
        assertEquals("Mario", active.get(0).getOwner().getFirstName());
    }

    @Test
    @DisplayName("an owner with no active items gets an empty list")
    void ownerWithoutActiveItems() {
        Item tent = item("Tenda", laura, LocalDateTime.of(2026, 12, 5, 10, 0));
        tent.suspend();
        items.save(tent);
        entityManager.flush();

        assertEquals(List.of(), items.findByOwnerIdAndStatusOrderByPublishedAtDesc(laura.getId(), ItemStatus.ACTIVE));
    }

    private void save(String title, User owner, LocalDateTime publishedAt) {
        items.save(item(title, owner, publishedAt));
    }

    private Item item(String title, User owner, LocalDateTime publishedAt) {
        Item item = new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), owner, diy, cassino);
        ReflectionTestUtils.setField(item, "publishedAt", publishedAt);
        return item;
    }
}
