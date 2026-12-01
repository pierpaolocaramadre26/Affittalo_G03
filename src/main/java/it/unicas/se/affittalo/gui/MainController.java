package it.unicas.se.affittalo.gui;

import java.util.Optional;

import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;

public class MainController {

    @FXML
    private Label userName;

    @FXML
    private Button publishButton;

    @FXML
    private Button logoutButton;

    @FXML
    private Button loginButton;

    @FXML
    private StackPane listContainer;

    private final AuthService auth;
    private final Navigator navigator;

    public MainController(AuthService auth, Navigator navigator) {
        this.auth = auth;
        this.navigator = navigator;
    }

    @FXML
    private void initialize() {
        refreshTopBar();
        showItems();
    }

    private void refreshTopBar() {
        Optional<User> user = auth.currentUser();
        boolean loggedIn = user.isPresent();

        userName.setText(user.map(u -> u.getFirstName() + " " + u.getLastName()).orElse(""));
        Forms.setShown(userName, loggedIn);
        Forms.setShown(logoutButton, loggedIn);
        Forms.setShown(loginButton, !loggedIn);

        publishButton.setDisable(!loggedIn);
        publishButton.setTooltip(loggedIn ? null : new Tooltip("Accedi per pubblicare un annuncio"));
    }

    @FXML
    private void onPublish() {
        navigator.openPublish(this::showItems);
    }

    @FXML
    private void onLogout() {
        auth.logout();
        navigator.showLogin();
    }

    @FXML
    private void onLogin() {
        navigator.showLogin();
    }

    private void showItems() {
    }
}
