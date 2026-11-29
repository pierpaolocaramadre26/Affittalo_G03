package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

/**
 * The window: the only class that extends {@link Application}, like
 * {@code LibraryWindow} in Lab 04.
 *
 * <p>JavaFX calls three methods, always in this order: {@link #init()} on a
 * background thread, before any graphics exist; {@link #start(Stage)} on the
 * JavaFX Application Thread, with the main window ready to be filled;
 * {@link #stop()} when the last window closes.
 */
public class AffittaloWindow extends Application {

    private PersistenceBootstrap bootstrap;

    /** Public and without arguments: JavaFX builds this class by reflection. */
    public AffittaloWindow() {
    }

    /** Takes the bootstrap started by the launcher. Nothing can be drawn here. */
    @Override
    public void init() {
        this.bootstrap = AffittaloGuiApp.bootstrap();
    }

    @Override
    public void start(Stage stage) {
        if (bootstrap == null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Affittalo");
            alert.setHeaderText(DatabaseUnavailableException.MESSAGE);
            alert.setContentText("Il database non risponde. Avvia Docker con «docker compose up -d» "
                    + "oppure usa il profilo h2 (vedi README), poi riapri l'applicazione.");
            alert.showAndWait();
            Platform.exit();
            return;
        }
        Navigator navigator = new Navigator(stage, bootstrap);
        // FIRST VERSION (#85): the login screen arrives with task #76, which replaces this file.
        navigator.showMain();
        stage.show();
    }

    /**
     * Closing the window does not close Spring: the connection pool would stay
     * open and the process would not end. The try avoids printing a stack trace
     * to someone who was only closing the program.
     */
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
