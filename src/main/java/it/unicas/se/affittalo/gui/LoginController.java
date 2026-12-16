package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidCredentialsException;
import it.unicas.se.affittalo.service.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML
    private TextField emailField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label errorLabel;

    private final AuthService auth;
    private final Navigator navigator;

    public LoginController(AuthService auth, Navigator navigator) {
        this.auth = auth;
        this.navigator = navigator;
    }

    @FXML
    private void initialize() {
        Platform.runLater(() -> emailField.requestFocus());
    }

    @FXML
    private void onLogin() {
        Forms.hideError(errorLabel);
        try {
            auth.login(emailField.getText(), passwordField.getText());
            navigator.showMain();
        } catch (InvalidCredentialsException refused) {
            Forms.showError(errorLabel, refused.getMessage());
            passwordField.clear();
            passwordField.requestFocus();
        } catch (DatabaseUnavailableException unreachable) {
            // Task #79: MySQL went down after startup. The message is the exact
            // text of the criterion («Servizio non disponibile, riprova più
            // tardi»); the fields keep what the user typed, so retrying is just
            // pressing «Accedi» again once the database is back. The connection
            // pool opens new connections by itself: no restart is needed.
            Forms.showError(errorLabel, unreachable.getMessage());
        }
    }

    @FXML
    private void onRegister() {
        navigator.showRegistration();
    }

    @FXML
    private void onBrowse() {
        navigator.showMain();
    }
}
