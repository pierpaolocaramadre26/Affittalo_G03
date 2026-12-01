package it.unicas.se.affittalo.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.service.AuthService;

/**
 * Startup with the database down (Taiga task #79, user story #75 criterion 6).
 *
 * <p>MySQL "switched off" is simulated with a URL on port 1 of localhost,
 * where nothing listens: the connection is refused exactly as when the Docker
 * container is stopped. No Docker is needed to run these tests.
 */
@DisplayName("PersistenceBootstrap with the database down")
class PersistenceBootstrapTest {

    /** A MySQL URL where nobody answers: the container "switched off". */
    private static final String MYSQL_OFF = "--spring.datasource.url=jdbc:mysql://127.0.0.1:1/affittalo_g03";

    @Test
    @DisplayName("MySQL off at startup gives «Servizio non disponibile, riprova più tardi», without hanging")
    void startupWithMySqlOffFailsWithTheUserMessage() {
        // At startup the pool gives up at the first refused connection, so this
        // takes a few seconds (mostly Spring starting). The limit only catches a
        // startup that hangs instead of answering.
        DatabaseUnavailableException e = assertTimeout(Duration.ofSeconds(20),
                () -> assertThrows(DatabaseUnavailableException.class,
                        () -> PersistenceBootstrap.start(MYSQL_OFF)));

        assertEquals("Servizio non disponibile, riprova più tardi", e.getMessage());
        // The technical cause is kept for the console, not thrown away.
        assertNotNull(e.getCause());
    }

    @Test
    @DisplayName("after a failed start, «Riprova» can start again once the database answers")
    void startCanBeRetriedAfterAFailure() {
        assertThrows(DatabaseUnavailableException.class, () -> PersistenceBootstrap.start(MYSQL_OFF));

        // Second attempt, now with a database that answers (H2 instead of a
        // restarted container): the same static method works again, so the
        // «Riprova» button can simply call it once more.
        PersistenceBootstrap bootstrap = PersistenceBootstrap.start("--spring.profiles.active=h2");
        try {
            assertNotNull(bootstrap.service(AuthService.class));
            assertEquals("H2 in memory", bootstrap.databaseDescription());
        } finally {
            bootstrap.stop();
        }
    }

    @Test
    @DisplayName("the connection timeout is short, so the window does not freeze for 30 s")
    void connectionTimeoutIsShort() throws IOException {
        Properties properties = new Properties();
        try (InputStream in = PersistenceBootstrapTest.class.getResourceAsStream("/application.properties")) {
            assertNotNull(in, "application.properties not found on the classpath");
            properties.load(in);
        }
        String timeout = properties.getProperty("spring.datasource.hikari.connection-timeout");
        assertNotNull(timeout, "spring.datasource.hikari.connection-timeout is missing");
        long millis = Long.parseLong(timeout.trim());
        assertTrue(millis >= 250 && millis <= 5000, "timeout should be between 250 ms and 5 s, is " + millis);
    }
}
