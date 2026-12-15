package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;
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
@EnabledIf(value = "mysqlIsUp", disabledReason = "MySQL is not reachable on localhost:3306: run 'docker compose up -d' first")
@DisplayName("Registration on MySQL (Docker)")
class UserRegistrationMySqlIT {

    /**
     * IntelliJ's "Run All Tests" does not know about the surefire excludes in
     * the pom, so it runs this class too. Without this check, a machine without
     * Docker would see a red test; with it, the test is reported as skipped.
     * JUnit calls this method before starting Spring: it only tries to open a
     * TCP connection to the MySQL port.
     */
    static boolean mysqlIsUp() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 3306), 500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Autowired
    private UserRegistrationService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private CityRepository cities;

    @Test
    @DisplayName("registers a user in MySQL and refuses the same email again")
    void registerOnMySql() throws RegistrationException {
        String email = "demo" + System.currentTimeMillis() + "@example.com";
        City cassino = savedCassino();

        User saved = service.register(new RegistrationRequest("Demo", "User", email, "Secret123!", cassino));

        assertNotNull(saved.getId());
        User fromDb = users.findByEmail(email).orElseThrow();
        assertTrue(encoder.matches("Secret123!", fromDb.getPasswordHash()));
        assertThrows(EmailAlreadyRegisteredException.class, () -> service.register(
                new RegistrationRequest("Demo", "User", email.toUpperCase(), "Other123!", cassino)));
        System.out.println("Saved in MySQL: " + fromDb + " hash=" + fromDb.getPasswordHash());
    }

    /** MySQL keeps its data between runs: reuse Cassino if an earlier run created it. */
    private City savedCassino() {
        City existing = cities.findByNameAndProvince("Cassino", "FR").orElse(null);
        if (existing != null) {
            return existing;
        }
        return cities.save(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
    }
}
