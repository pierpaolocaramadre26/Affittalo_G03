package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import jakarta.persistence.PersistenceException;

/**
 * The constraints of the schema, checked on H2 with native SQL that bypasses
 * the Java code: if a wrong row is refused, it is the database that refuses it
 * (tasks #83, #100 and #167). The same cases are run on MySQL in Docker by
 * {@code db/verify-schema-mysql.sql}.
 */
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

    // ----------------------------------------------------------------------
    // Availabilities and bookings (task #100, user story #96)
    // ----------------------------------------------------------------------

    /** An item saved with JPA: the rows below need one to point to. */
    private Long persistItem() {
        Item drill = entityManager.persist(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"),
                entityManager.find(User.class, ownerId),
                entityManager.find(Category.class, categoryId),
                entityManager.find(City.class, cityId)));
        entityManager.flush();
        return drill.getId();
    }

    private void insertAvailability(Long item, String start, String end) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO availabilities (item_id, start_date, end_date) VALUES (?1, ?2, ?3)")
                .setParameter(1, item)
                .setParameter(2, LocalDate.parse(start))
                .setParameter(3, LocalDate.parse(end))
                .executeUpdate();
    }

    private void insertBooking(Long item, String status) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO bookings (item_id, renter_id, start_date, end_date, requested_at, "
                        + "status, price_per_day, deposit, total) "
                        + "VALUES (?1, ?2, ?3, ?4, CURRENT_TIMESTAMP, ?5, 8.50, 30.00, 25.50)")
            .setParameter(1, item)
                .setParameter(2, ownerId)
                .setParameter(3, LocalDate.parse("2027-05-05"))
                .setParameter(4, LocalDate.parse("2027-05-07"))
                .setParameter(5, status)
                .executeUpdate();
    }

    private long count(String table) {
        return ((Number) entityManager.getEntityManager()
                .createNativeQuery("SELECT COUNT(*) FROM " + table).getSingleResult()).longValue();
    }

    @Test
    @DisplayName("a valid availability and a valid booking are accepted: the inserts themselves are not broken")
    void validAvailabilityAndBookingAreAccepted() {
        Long item = persistItem();
        insertAvailability(item, "2027-05-05", "2027-05-05");
        insertBooking(item, "PENDING");

        assertEquals(1, count("availabilities"));
        assertEquals(1, count("bookings"));
    }

    @Test
    @DisplayName("CHECK: an availability whose end comes before its start is refused by the database")
    void availabilityEndingBeforeStartIsRefused() {
        Long item = persistItem();
        assertThrows(PersistenceException.class, () -> insertAvailability(item, "2027-05-07", "2027-05-05"));
    }

    @Test
    @DisplayName("CHECK: a booking whose status is not one of the six is refused by the database")
    void bookingWithUnknownStatusIsRefused() {
        Long item = persistItem();
        assertThrows(PersistenceException.class, () -> insertBooking(item, "UNKNOWN"));
    }

    @Test
    @DisplayName("FOREIGN KEY: a booking of an item that does not exist is refused")
    void bookingOfUnknownItemIsRefused() {
        assertThrows(PersistenceException.class, () -> insertBooking(999_999L, "PENDING"));
    }

    // ----------------------------------------------------------------------
    // Status of the items and messages (task #167, user story #162)
    // ----------------------------------------------------------------------

    private void insertItemWithStatus(String status) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO items (title, price_per_day, deposit, status, published_at, "
                        + "owner_id, category_id, city_id) VALUES ('Trapano', 8.50, 30.00, ?1, CURRENT_TIMESTAMP, "
                        + "?2, ?3, ?4)")
                .setParameter(1, status)
                .setParameter(2, ownerId)
                .setParameter(3, categoryId)
                .setParameter(4, cityId)
                .executeUpdate();
    }

    /** A second user, so that a message has someone to go to. */
    private Long persistLaura() {
        User laura = entityManager.persist(new User("Laura", "Bianchi", "laura@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy",
                entityManager.find(City.class, cityId)));
        entityManager.flush();
        return laura.getId();
    }

    private void insertMessage(Long sender, Long recipient, String text) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read) "
                        + "VALUES (?1, ?2, ?3, CURRENT_TIMESTAMP, FALSE)")
                .setParameter(1, sender)
                .setParameter(2, recipient)
                .setParameter(3, text)
                .executeUpdate();
    }

    @Test
    @DisplayName("CHECK: an item with DELETED status is accepted (soft delete, user story #156)")
    void deletedItemIsAccepted() {
        insertItemWithStatus("DELETED");
        assertEquals(1, countItems());
    }

    @Test
    @DisplayName("CHECK: an item whose status is not ACTIVE, SUSPENDED or DELETED is refused by the database")
    void itemWithUnknownStatusIsRefused() {
        assertThrows(PersistenceException.class, () -> insertItemWithStatus("UNKNOWN"));
    }

    @Test
    @DisplayName("a valid message is accepted: the insert itself is not broken")
    void validMessageIsAccepted() {
        Long laura = persistLaura();
        insertMessage(ownerId, laura, "Ciao, il trapano è ancora disponibile?");
        assertEquals(1, count("messages"));
    }

    @Test
    @DisplayName("CHECK: an empty message is refused by the database")
    void emptyMessageIsRefused() {
        Long laura = persistLaura();
        assertThrows(PersistenceException.class, () -> insertMessage(ownerId, laura, ""));
    }

    @Test
    @DisplayName("CHECK: a message of only spaces is refused by the database")
    void blankMessageIsRefused() {
        Long laura = persistLaura();
        assertThrows(PersistenceException.class, () -> insertMessage(ownerId, laura, "   "));
    }

    @Test
    @DisplayName("CHECK: a message to oneself is refused by the database")
    void messageToOneselfIsRefused() {
        assertThrows(PersistenceException.class, () -> insertMessage(ownerId, ownerId, "Ciao"));
    }

    @Test
    @DisplayName("FOREIGN KEY: a message to a user who does not exist is refused")
    void messageToUnknownUserIsRefused() {
        assertThrows(PersistenceException.class, () -> insertMessage(ownerId, 999_999L, "Ciao"));
    }
}
