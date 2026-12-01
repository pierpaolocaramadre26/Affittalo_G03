package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.InvalidCredentialsException;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;

/**
 * Registration and login together on H2 (Taiga task #78).
 *
 * <p>Here nothing is fake: an H2 database in memory, the real repository, the
 * two real services and the BCrypt bean of {@link PasswordConfig}. The unit
 * tests in {@code AuthServiceTest} use a mock, so they cannot prove that the
 * hash saved by registration is the one the login can verify: this test does.
 *
 * <p>{@code @DataJpaTest} starts only the JPA part of Spring (entities,
 * repositories, H2), so with {@code @Import} we add the three classes it would
 * not load on its own. Every test runs in a transaction that is rolled back at
 * the end, so the tests do not leave data for each other.
 */
@DataJpaTest
@Import({ UserRegistrationService.class, AuthService.class, PasswordConfig.class })
@DisplayName("Login on H2")
class AuthServiceH2Test {

    private static final String PASSWORD = "Secret123!";

    @Autowired
    private UserRegistrationService registration;

    @Autowired
    private AuthService auth;

    @Autowired
    private CityRepository cities;

    /**
     * Before every test: save a city (every user needs one, it is a foreign key)
     * and register Mario through the real registration service.
     */
    @BeforeEach
    void registerMario() throws RegistrationException {
        City cassino = cities.save(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        registration.register(new RegistrationRequest("Mario", "Rossi", "mario@example.com", PASSWORD, cassino));
    }

    /** Mario logs in with the password he chose at registration, and is logged in. */
    @Test
    @DisplayName("a registered user logs in with the password chosen at registration")
    void registeredUserLogsIn() throws InvalidCredentialsException {
        User logged = auth.login("mario@example.com", PASSWORD);

        assertEquals("Mario", logged.getFirstName());
        assertTrue(auth.isLoggedIn());
    }

    /**
     * Criterion 2 on the real database: a wrong password for Mario and an
     * email nobody registered give the same message.
     */
    @Test
    @DisplayName("wrong password and unknown email: the same «Email o password errate»")
    void wrongCredentialsOnRealDatabase() {
        InvalidCredentialsException wrongPassword = assertThrows(InvalidCredentialsException.class,
                () -> auth.login("mario@example.com", "WrongPass1!"));
        InvalidCredentialsException unknownEmail = assertThrows(InvalidCredentialsException.class,
                () -> auth.login("luigi@example.com", PASSWORD));

        assertEquals("Email o password errate", wrongPassword.getMessage());
        assertEquals(wrongPassword.getMessage(), unknownEmail.getMessage());
    }
}
