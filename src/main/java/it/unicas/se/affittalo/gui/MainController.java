package it.unicas.se.affittalo.gui;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

/**
 * FIRST VERSION (#85): the main window, still empty.
 *
 * <p>Task #76 replaces this file with the version that shows the user's name,
 * enables «Pubblica annuncio» and handles «Esci» / «Accedi».
 */
public class MainController {

    @FXML
    private Label userName;

    @FXML
    private Button publishButton;

    @FXML
    private Button logoutButton;

    @FXML
    private Button loginButton;

    /** Called by the FXMLLoader once the @FXML fields are injected. */
    @FXML
    private void initialize() {
        Forms.setShown(userName, false);
        Forms.setShown(logoutButton, false);
        Forms.setShown(loginButton, false);
        publishButton.setDisable(true);
    }

    @FXML
    private void onPublish() {
    }

    @FXML
    private void onLogout() {
    }

    @FXML
    private void onLogin() {
    }
}
