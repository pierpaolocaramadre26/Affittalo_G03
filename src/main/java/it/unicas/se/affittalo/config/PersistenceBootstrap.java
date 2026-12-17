package it.unicas.se.affittalo.config;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import it.unicas.se.affittalo.AffittaloApplication;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;

/**
 * The switch that turns Spring on and off, as in Lab 04.
 *
 * <pre>
 *   PersistenceBootstrap bootstrap = PersistenceBootstrap.start(args);
 *   AuthService auth = bootstrap.service(AuthService.class);
 *   // ... the window lives ...
 *   bootstrap.stop();
 * </pre>
 *
 * <p>This is the only class the GUI uses to reach Spring, and the GUI does not
 * import a single Spring type: it receives plain services. If one day the
 * services were built by hand instead of by Spring, only this class would change.
 */
public final class PersistenceBootstrap {

    private final ConfigurableApplicationContext context;
    private final String databaseDescription;

    private PersistenceBootstrap(ConfigurableApplicationContext context) {
        this.context = context;
        this.databaseDescription = describe(context.getEnvironment());
    }

    /**
     * Starts Spring without a web server: reads application.properties (plus
     * application-h2.properties when the h2 profile is active), opens the
     * connection pool, lets Hibernate create the missing tables, generates the
     * repositories and builds the services.
     *
     * <p>It is the slow step, and the one that fails when MySQL is not running.
     *
     * @param args the command-line arguments, passed on to Spring
     * @return the started bootstrap
     * @throws DatabaseUnavailableException if Spring cannot start
     */
    public static PersistenceBootstrap start(String... args) {
        try {
            ConfigurableApplicationContext context = new SpringApplicationBuilder(AffittaloApplication.class)
                    .web(WebApplicationType.NONE)
                    // Spring Boot sets java.awt.headless=true by default: on macOS JavaFX then finds no screen.
                    .headless(false)
                    .run(args);
            return new PersistenceBootstrap(context);
        } catch (RuntimeException failure) {
            throw new DatabaseUnavailableException(failure);
        }
    }

    /**
     * A ready-made service, e.g. {@code service(AuthService.class)}.
     *
     * <p>This asks for an object instead of receiving it: the Service Locator
     * pattern, not dependency injection (see PATTERN.md of Lab 04). It is
     * accepted here, and only here, because this class sits exactly on the
     * border between the world managed by Spring and the rest of the program.
     */
    public <T> T service(Class<T> type) {
        return context.getBean(type);
    }

    /** "MySQL on localhost:3306/affittalo_g03" or "H2 in memory", for the window title. */
    public String databaseDescription() {
        return databaseDescription;
    }

    /** Closes Spring and the connection pool. Calling it twice does no harm. */
    public void stop() {
        if (context.isActive()) {
            context.close();
        }
    }

    private static String describe(Environment environment) {
        String url = environment.getProperty("spring.datasource.url", "");
        if (url.startsWith("jdbc:h2:")) {
            return "H2 in memory";
        }
        if (url.startsWith("jdbc:mysql://")) {
            String rest = url.substring("jdbc:mysql://".length());
            int parameters = rest.indexOf('?');
            // The part after '?' (the connection parameters) is left out, if there is one.
            String hostAndDatabase = rest;
            if (parameters >= 0) {
                hostAndDatabase = rest.substring(0, parameters);
            }
            return "MySQL on " + hostAndDatabase;
        }
        if (url.isBlank()) {
            return "no database configured";
        }
        return url;
    }
}
