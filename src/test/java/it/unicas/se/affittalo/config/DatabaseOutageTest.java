package it.unicas.se.affittalo.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;

import org.h2.tools.Server;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidCredentialsException;
import it.unicas.se.affittalo.service.AuthService;

/**
 * The "Finito quando" of Taiga task #79, automated: with the database switched
 * off the login shows the message and the app keeps working; switched on again,
 * the login works, without restarting the app.
 *
 * <h2>How the container is "switched off" without Docker</h2>
 * <p>H2 can run as a real database server on a TCP port, like MySQL in the
 * container. The app connects to it over the network, through the same
 * connection pool (HikariCP) it uses with MySQL. Stopping the server is the
 * same, for the app, as {@code docker compose stop}; starting it again on the
 * same port is {@code docker compose start}. The data is in a file of a
 * temporary folder, so the tables survive the restart, as in the MySQL volume.
 */
@DisplayName("Login while the database goes down and comes back")
class DatabaseOutageTest {

    private static final String MESSAGE = "Servizio non disponibile, riprova più tardi";

    @TempDir
    Path dataFolder;

    private Server server;
    private PersistenceBootstrap bootstrap;

    @AfterEach
    void tearDown() {
        if (bootstrap != null) {
            bootstrap.stop();
        }
        if (server != null) {
            server.stop();
        }
    }

    @Test
    @DisplayName("database off: message at once; database on again: login works without restarting")
    void loginSurvivesAnOutage() throws Exception {
        server = startServer("0");                      // "0" = any free port
        int port = server.getPort();

        bootstrap = PersistenceBootstrap.start(
                "--spring.datasource.url=jdbc:h2:tcp://localhost:" + port + "/affittalo",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.jpa.hibernate.ddl-auto=update");
        AuthService auth = bootstrap.service(AuthService.class);

        // 1. Database on: a wrong login is refused by the service, so the database answered.
        assertThrows(InvalidCredentialsException.class, () -> auth.login("nobody@example.com", "whatever"));

        // 2. "docker compose stop": the server goes away.
        server.stop();

        // The message must arrive within a few seconds (connection timeout 3 s),
        // not after Hikari's default 30 s with a frozen window.
        DatabaseUnavailableException down = assertTimeout(Duration.ofSeconds(10),
                () -> assertThrows(DatabaseUnavailableException.class,
                        () -> auth.login("nobody@example.com", "whatever")));
        assertEquals(MESSAGE, down.getMessage());

        // 3. "docker compose start": same port, same data.
        server = startServer(String.valueOf(port));

        // A person needs at least a second to press «Accedi» again. That pause
        // matters: HikariCP checks that a pooled connection is still alive only
        // when it has been idle for more than 0.5 s, and then throws away the
        // connections left over from before the restart. Without the pause the
        // test would get one of those dead connections, something no real
        // click can do.
        Thread.sleep(1_000);

        // Pressing «Accedi» again works: the pool opened a new connection by itself.
        assertThrows(InvalidCredentialsException.class, () -> auth.login("nobody@example.com", "whatever"));
    }

    /** An H2 server on the given port that keeps its files in the temporary folder. */
    private Server startServer(String port) throws SQLException {
        return Server.createTcpServer(
                "-tcpPort", port,
                "-baseDir", dataFolder.toString(),
                "-ifNotExists").start();
    }
}
