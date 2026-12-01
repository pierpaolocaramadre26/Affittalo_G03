package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

public class AffittaloWindow extends Application {

    private PersistenceBootstrap bootstrap;

    public AffittaloWindow() {
    }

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
        navigator.showLogin();
        stage.show();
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
