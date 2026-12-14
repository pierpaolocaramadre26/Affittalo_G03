package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import javafx.application.Application;

/**
 * The entry point (the {@code main.class} of pom.xml): turns on Spring, then
 * the window, like {@code LibraryGuiApp} in Lab 04.
 *
 * <h2>Why this class does not extend {@code Application}</h2>
 * <p>In a project without {@code module-info.java}, if the class holding
 * {@code main} extends {@code Application}, the JVM checks that the JavaFX
 * modules are on the module path and stops with "JavaFX runtime components are
 * missing" before running a single line of ours. A separate launcher class that
 * knows nothing about JavaFX avoids the check.
 *
 * <h2>One difference from Lab 04</h2>
 * <p>When the database does not answer, Lab 04 prints an explanation and exits
 * without opening any window. We print the same explanation for the developer,
 * but then open JavaFX anyway: who starts the app with a double click never sees
 * the console. The window shows «Servizio non disponibile, riprova più tardi»
 * and a «Riprova» button, and stays open until the database answers (task #79,
 * user story #75 criterion 6; see {@link UnavailableController}).
 */
public final class AffittaloGuiApp {

    /**
     * Spring, as started by {@code main}; {@code null} if it did not start.
     *
     * <p>A mutable static field is usually a smell. It is accepted here for the
     * same reason as in Lab 04: {@code Application.launch} receives a class, not
     * an object, and builds the window itself with the no-argument constructor,
     * so there is no other way to hand it anything.
     */
    private static PersistenceBootstrap bootstrap;

    /** Launcher class: no instances. */
    private AffittaloGuiApp() {
    }

    public static void main(String[] args) {
        try {
            bootstrap = PersistenceBootstrap.start(args);
        } catch (DatabaseUnavailableException unreachable) {
            explain(unreachable);
        }
        // launch() does not return until the last window is closed.
        Application.launch(AffittaloWindow.class, args);
    }

    /** The started bootstrap for the window, or {@code null} if starting failed. */
    static PersistenceBootstrap bootstrap() {
        return bootstrap;
    }

    /** Explains on the console why the database is not reachable and what to do. */
    private static void explain(DatabaseUnavailableException unreachable) {
        // The original error of the driver, if there is one; otherwise the exception itself.
        Throwable cause;
        if (unreachable.getCause() != null) {
            cause = unreachable.getCause();
        } else {
            cause = unreachable;
        }
        System.err.println();
        System.err.println("Affittalo cannot reach the database.");
        System.err.println("Technical detail: " + cause.getMessage());
        System.err.println();
        System.err.println("  1) Start MySQL:  docker compose up -d   and press 'Riprova' in the window;");
        System.err.println("  2) or work without Docker, with the h2 profile (then restart the app):");
        System.err.println("       Windows (PowerShell):  $env:SPRING_PROFILES_ACTIVE=\"h2\"");
        System.err.println("       Linux and macOS:       export SPRING_PROFILES_ACTIVE=h2");
        System.err.println();
    }
}
