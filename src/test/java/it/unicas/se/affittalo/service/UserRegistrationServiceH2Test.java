package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * End-to-end on H2: real service, real repository, real BCrypt bean, real
 * database. @DataJpaTest starts only JPA, so we @Import the two classes it
 * would not load on its own.
 */
@DataJpaTest
@Import({ UserRegistrationService.class, PasswordConfig.class })
@DisplayName("Registration on H2")
class UserRegistrationServiceH2Test {

    @Autowired
    private UserRegistrationService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private CityRepository cities;

    /** Every user needs a city that exists in the database (foreign key). */
    private City cassino;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
    }

    @Test
    @DisplayName("a registered user is in the database, with a verifiable hash")
    void registerAndReadBack() throws RegistrationException {
        User saved = service.register(new RegistrationRequest(
                "Mario", "Rossi", "Mario@Example.com", "Secret123!", cassino));

        assertNotNull(saved.getId());
        User fromDb = users.findByEmail("mario@example.com").orElseThrow();
        assertEquals(saved.getId(), fromDb.getId());
        assertTrue(encoder.matches("Secret123!", fromDb.getPasswordHash()));
    }

    @Test
    @DisplayName("the same email with different case cannot register twice")
    void duplicateIgnoringCase() throws RegistrationException {
        service.register(new RegistrationRequest("Mario", "Rossi", "mario@example.com", "Secret123!", cassino));

        assertThrows(EmailAlreadyRegisteredException.class, () -> service.register(
                new RegistrationRequest("Other", "Person", "MARIO@EXAMPLE.COM", "Another123!", cassino)));
        assertEquals(1, users.count());
    }
}
