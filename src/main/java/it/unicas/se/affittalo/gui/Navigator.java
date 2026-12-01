package it.unicas.se.affittalo.gui;

import java.io.IOException;
import java.net.URL;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.service.AuthService;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class Navigator {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";
    private static final String STYLE_SHEET = FXML_FOLDER + "stile.css";

    private final Stage stage;
    private final Scene scene;
    private final PersistenceBootstrap bootstrap;

    public Navigator(Stage stage, PersistenceBootstrap bootstrap) {
        this.stage = stage;
        this.bootstrap = bootstrap;
        this.scene = new Scene(new StackPane(), 1100, 720);
        scene.getStylesheets().add(styleSheet());
        stage.setTitle("Affittalo — " + bootstrap.databaseDescription());
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
    }

    public void showLogin() {
        LoginController controller = new LoginController(bootstrap.service(AuthService.class), this);
        scene.setRoot(load("accesso.fxml", controller));
    }

    public void showMain() {
        MainController controller = new MainController(bootstrap.service(AuthService.class), this);
        scene.setRoot(load("principale.fxml", controller));
    }

    public void showRegistration() {
        Forms.inform(stage, "Registrazione non ancora disponibile",
                "La schermata di registrazione arriva con la task #62.");
    }

    public void openPublish(Runnable afterPublish) {
        Forms.inform(stage, "Pubblicazione non ancora disponibile",
                "Il modulo di pubblicazione arriva con la task #70.");
    }

    static Parent load(String fxmlFile, Object controller) {
        URL resource = Navigator.class.getResource(FXML_FOLDER + fxmlFile);
        if (resource == null) {
            throw new IllegalStateException("FXML file not found on the classpath: " + fxmlFile);
        }
        FXMLLoader loader = new FXMLLoader(resource);
        loader.setControllerFactory(declaredType -> {
            if (!declaredType.isInstance(controller)) {
                throw new IllegalStateException("The fx:controller of " + fxmlFile + " declares "
                        + declaredType.getName() + ", but a " + controller.getClass().getName() + " was passed");
            }
            return controller;
        });
        try {
            return loader.load();
        } catch (IOException unreadable) {
            throw new IllegalStateException("Could not load " + fxmlFile, unreadable);
        }
    }

    private static String styleSheet() {
        URL css = Navigator.class.getResource(STYLE_SHEET);
        if (css == null) {
            throw new IllegalStateException("stile.css not found on the classpath");
        }
        return css.toExternalForm();
    }
}
