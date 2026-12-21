package it.unicas.se.affittalo.gui;

import java.util.List;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class AffittaloWindow extends Application {

    /**
     * Spring and the services, or {@code null} while the database has not
     * answered yet. Starts from what {@link AffittaloGuiApp#main} obtained, and
     * is set again when «Riprova» succeeds (task #79).
     */
    private PersistenceBootstrap bootstrap;

    private Stage stage;

    public AffittaloWindow() {
    }

    @Override
    public void init() {
        this.bootstrap = AffittaloGuiApp.bootstrap();
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Logo.setIcons(stage);
        if (bootstrap == null) {
            // Task #79: the database did not answer at startup. Instead of an
            // alert followed by Platform.exit(), the window stays open on the
            // «Servizio non disponibile» screen, with a «Riprova» button.
            showUnavailable();
        } else {
            openApplication();
        }
        stage.show();
    }

    /** The normal start: the login screen. Navigator puts its own scene on the stage. */
    private void openApplication() {
        Navigator navigator = new Navigator(stage, bootstrap);
        navigator.showLogin();
    }

    /** The «Servizio non disponibile, riprova più tardi» screen (task #79). */
    private void showUnavailable() {
        // Same command-line arguments as the first attempt (e.g. --spring.profiles.active=h2).
        String[] args = rawArguments();
        UnavailableController controller = new UnavailableController(
                () -> PersistenceBootstrap.start(args),
                started -> connected(started));
        Scene scene = new Scene(Navigator.load("non-disponibile.fxml", controller), 1100, 720);
        scene.getStylesheets().add(Navigator.styleSheet());
        stage.setTitle("Affittalo — database non raggiungibile");
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
    }

    /** Called on the JavaFX thread when «Riprova» managed to start the database. */
    private void connected(PersistenceBootstrap started) {
        if (!stage.isShowing()) {
            // The user closed the window while the attempt was running:
            // nobody will use it, so close Spring at once.
            started.stop();
            return;
        }
        this.bootstrap = started;
        openApplication();
    }

    private String[] rawArguments() {
        Parameters parameters = getParameters();
        List<String> raw;
        if (parameters == null) {
            raw = List.of();
        } else {
            raw = parameters.getRaw();
        }
        return raw.toArray(new String[0]);
    }

    @Override
    public void stop() {
        if (bootstrap == null) {
            return;
        }
        try {
            bootstrap.stop();
        } catch (RuntimeException shutdownFailure) {
            System.err.println("Could not stop the persistence layer: " + shutdownFailure.getMessage());
        }
    }
}
