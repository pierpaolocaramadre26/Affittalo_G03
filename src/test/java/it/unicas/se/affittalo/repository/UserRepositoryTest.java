package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;

/**
 * Repository tests on an in-memory H2 database. @DataJpaTest starts only JPA
 * (no services, no GUI) and rolls back each test, so tests do not see each
 * other's data.
 */
@DataJpaTest
@DisplayName("UserRepository on H2")
class UserRepositoryTest {

    /** A syntactically valid BCrypt hash, so the column length is realistic. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private UserRepository users;

    @Autowired
    private CityRepository cities;

    private City cassino;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
    }

    @Test
    @DisplayName("save assigns an id, and findByEmail finds the user again")
    void saveAndFindByEmail() {
        User saved = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));

        assertNotNull(saved.getId());
        User found = users.findByEmail("mario@example.com").orElseThrow();
        assertEquals("Mario", found.getFirstName());
        assertEquals(HASH, found.getPasswordHash());
        assertNotNull(found.getRegisteredAt());
        assertEquals("Cassino", found.getCity().getName());
    }

    @Test
    @DisplayName("existsByEmail is true only for registered emails")
    void existsByEmail() {
        users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));

        assertTrue(users.existsByEmail("mario@example.com"));
        assertFalse(users.existsByEmail("luigi@example.com"));
    }

    @Test
    @DisplayName("the database rejects a second user with the same email")
    void uniqueEmailConstraint() {
        users.saveAndFlush(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));

        // saveAndFlush forces the INSERT now: with plain save Hibernate could
        // postpone it, and the violation would surface only at commit.
        assertThrows(DataIntegrityViolationException.class, () ->
                users.saveAndFlush(new User("Other", "Person", "mario@example.com", HASH, cassino)));
    }
}
