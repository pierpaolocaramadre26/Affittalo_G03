package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import jakarta.persistence.PersistenceException;

@DataJpaTest
@DisplayName("The constraints of the database schema")
class SchemaConstraintsTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private CategoryRepository categories;

    private Long ownerId;
    private Long categoryId;
    private Long cityId;

    @BeforeEach
    void setUp() {
        City cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = entityManager.persist(new Category("Fai da te"));
        User mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        entityManager.flush();
        ownerId = mario.getId();
        categoryId = diy.getId();
        cityId = cassino.getId();
    }

    private void insertItem(String price, String deposit, Long owner) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO items (title, price_per_day, deposit, status, published_at, "
                        + "owner_id, category_id, city_id) VALUES (?1, ?2, ?3, 'ACTIVE', CURRENT_TIMESTAMP, ?4, ?5, ?6)")
                .setParameter(1, "Trapano")
                .setParameter(2, new BigDecimal(price))
                .setParameter(3, new BigDecimal(deposit))
                .setParameter(4, owner)
                .setParameter(5, categoryId)
                .setParameter(6, cityId)
                .executeUpdate();
    }

    private long countItems() {
        return ((Number) entityManager.getEntityManager()
                .createNativeQuery("SELECT COUNT(*) FROM items").getSingleResult()).longValue();
    }

    @Test
    @DisplayName("a valid row is accepted: the test itself is not broken")
    void validRowIsAccepted() {
        insertItem("8.50", "30.00", ownerId);
        assertEquals(1, countItems());
    }

    @Test
    @DisplayName("CHECK: a price per day of zero is refused by the database")
    void zeroPriceIsRefused() {
        assertThrows(PersistenceException.class, () -> insertItem("0.00", "30.00", ownerId));
    }

    @Test
    @DisplayName("CHECK: a negative price per day is refused by the database")
    void negativePriceIsRefused() {
        assertThrows(PersistenceException.class, () -> insertItem("-5.00", "30.00", ownerId));
    }

    @Test
    @DisplayName("CHECK: a negative deposit is refused by the database")
    void negativeDepositIsRefused() {
        assertThrows(PersistenceException.class, () -> insertItem("8.50", "-1.00", ownerId));
    }

    @Test
    @DisplayName("CHECK: a zero deposit is accepted")
    void zeroDepositIsAccepted() {
        insertItem("8.50", "0.00", ownerId);
        assertEquals(1, countItems());
    }

    @Test
    @DisplayName("FOREIGN KEY: an item whose owner does not exist is refused")
    void unknownOwnerIsRefused() {
        assertThrows(PersistenceException.class, () -> insertItem("8.50", "30.00", 999_999L));
    }

    @Test
    @DisplayName("UNIQUE: two categories with the same name are refused")
    void duplicateCategoryIsRefused() {
        assertThrows(DataIntegrityViolationException.class,
                () -> categories.saveAndFlush(new Category("Fai da te")));
    }
}
