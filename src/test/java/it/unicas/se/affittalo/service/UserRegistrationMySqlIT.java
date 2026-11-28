package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Integration test on the real MySQL in Docker (application.properties, no
 * profile). The name ends in "IT", so "./mvnw test" skips it (see the
 * surefire excludes in pom.xml): it needs "docker compose up -d" first.
 *
 * <p>Run it on purpose with: ./mvnw test -Dtest=UserRegistrationMySqlIT
 * (or with the green arrow in IntelliJ).
 *
 * <p>Unlike @DataJpaTest, @SpringBootTest does NOT roll back: the user stays in
 * the "users" table, so you can look at it (and at its hash) in MySQL.
 * Each run uses a new email, so it can be run many times.
 */
@SpringBootTest
@DisplayName("Registration on MySQL (Docker)")
class UserRegistrationMySqlIT {

    @Autowired
    private UserRegistrationService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    @DisplayName("registers a user in MySQL and refuses the same email again")
    void registerOnMySql() throws RegistrationException {
        String email = "demo" + System.currentTimeMillis() + "@example.com";

        User saved = service.register(new RegistrationRequest("Demo", "User", email, "Secret123!", "Cassino"));

        assertNotNull(saved.getId());
        User fromDb = users.findByEmail(email).orElseThrow();
        assertTrue(encoder.matches("Secret123!", fromDb.getPasswordHash()));
        assertThrows(EmailAlreadyRegisteredException.class, () -> service.register(
                new RegistrationRequest("Demo", "User", email.toUpperCase(), "Other123!", "Roma")));
        System.out.println("Saved in MySQL: " + fromDb + " hash=" + fromDb.getPasswordHash());
    }
}
