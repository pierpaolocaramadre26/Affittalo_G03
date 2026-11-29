package it.unicas.se.affittalo.gui;

import java.io.IOException;
import java.net.URL;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Builds the screens and moves from one to another.
 *
 * <p>Every controller is created here with {@code new}, receiving its services
 * in the constructor: dependency injection done by hand, like
 * {@code new MainView(service, ...)} in Lab 04. The services come from
 * {@link PersistenceBootstrap#service(Class)}.
 *
 * <p>One single {@link Scene} for the whole life of the program: changing
 * screen only changes its root ({@code setRoot}), so the window keeps its size,
 * its position and its style sheet.
 *
 * <p>FIRST VERSION (#85): only the empty main window. Each GUI task replaces
 * this file with a version that knows one more screen.
 */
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

    /** The main window: top bar and, with task #71, the list of items. */
    public void showMain() {
        scene.setRoot(load("principale.fxml", new MainController()));
    }

    /**
     * Loads an FXML file with a controller we built ourselves, as
     * {@code Resources.loadFxml} does in Lab 04.
     *
     * <p>The file still names its controller in {@code fx:controller}. The
     * factory does not create a new one: it returns ours, after checking that it
     * is of the declared type, so that a wrong pairing fails here with a clear
     * message instead of later with a NullPointerException.
     */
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
