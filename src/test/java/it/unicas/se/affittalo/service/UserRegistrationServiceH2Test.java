package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    /**
     * Story #19, criterion 8: "in the database the password is not readable"
     * (task #65: the saved password must differ from the one typed).
     *
     * <p>How: we register a user through the real service, then read the row
     * back from H2 with the repository, so we look at what was really written
     * to the table and not at the object the service returned. Then we check:
     * <ol>
     *   <li>the stored value is not the plain password;</li>
     *   <li>the plain password does not even appear inside it;</li>
     *   <li>it is a BCrypt hash ($2a$ prefix, 60 characters), so it cannot be
     *       turned back into the password;</li>
     *   <li>the hash still matches the password with BCrypt, which is how the
     *       login (task #77) checks the credentials.</li>
     * </ol>
     */
    @Test
    @DisplayName("the password saved in the database differs from the one typed (criterion 8)")
    void storedPasswordIsNotPlainText() throws RegistrationException {
        String typedPassword = "Secret123!";
        service.register(new RegistrationRequest("Mario", "Rossi", "mario@example.com", typedPassword, cassino));

        // Read the user again from the database, not from the service's return value.
        String stored = users.findByEmail("mario@example.com").orElseThrow().getPasswordHash();

        // 1-2. The plain password is not stored, not even as part of the value.
        assertNotEquals(typedPassword, stored, "the password must not be saved in plain text");
        assertTrue(!stored.contains(typedPassword), "the plain password must not appear inside the stored value");

        // 3. The value is a BCrypt hash: fixed prefix and fixed length of 60 characters.
        assertTrue(stored.startsWith("$2a$"), "BCrypt hashes start with $2a$");
        assertEquals(60, stored.length(), "a BCrypt hash is always 60 characters long");

        // 4. The hash can be verified (this is what the login does), but only with the right password.
        assertTrue(encoder.matches(typedPassword, stored));
        assertTrue(!encoder.matches("WrongPassword1", stored));
    }

    @Test
    @DisplayName("the same email with different case cannot register twice")
    void duplicateIgnoringCase() throws RegistrationException {
        service.register(new RegistrationRequest("Mario", "Rossi", "mario@example.com", "Secret123!", cassino));

        assertThrows(EmailAlreadyRegisteredException.class, () -> service.register(
                new RegistrationRequest("Other", "Person", "MARIO@EXAMPLE.COM", "Another123!", cassino)));
        assertEquals(1, users.count());
    }

    @Test
    @DisplayName("task #210: a new registered user is not an administrator")
    void newUserIsNotAdministrator() throws RegistrationException {
        service.register(new RegistrationRequest("Anna", "Neri", "anna.neri@example.com", "Secret123!", cassino));

        assertFalse(users.findByEmail("anna.neri@example.com").orElseThrow().isAdministrator());
    }

    @Test
    @DisplayName("task #222: a new registered user has no profile photo")
    void newUserHasNoProfilePhoto() throws RegistrationException {
        service.register(new RegistrationRequest("Anna", "Neri", "anna.neri@example.com", "Secret123!", cassino));

        assertNull(users.findByEmail("anna.neri@example.com").orElseThrow().getProfilePhoto());
    }
}
