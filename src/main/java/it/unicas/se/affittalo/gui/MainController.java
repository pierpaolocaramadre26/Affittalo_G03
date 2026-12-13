package it.unicas.se.affittalo.gui;

import java.util.Optional;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.layout.StackPane;

public class MainController {

    @FXML
    private Hyperlink userName;

    @FXML
    private Button publishButton;

    @FXML
    private Button myRequestsButton;

    @FXML
    private Button logoutButton;

    @FXML
    private Button loginButton;

    @FXML
    private StackPane listContainer;

    private final AuthService auth;
    private final Navigator navigator;

    /** The list of listings with its filters (task #71), shown under the top bar. */
    private final ItemListController itemList;

    /**
     * The list as it was loaded once. Task #103: the details of a listing take
     * its place and «Torna all'elenco» puts this same node back, so category,
     * city and scroll position are exactly as the user left them.
     */
    private Parent listView;

    public MainController(AuthService auth, ItemListController itemList, Navigator navigator) {
        this.auth = auth;
        this.itemList = itemList;
        this.navigator = navigator;
    }

    @FXML
    private void initialize() {
        refreshTopBar();
        // Task #71: the list is a screen of its own (elenco.fxml) placed in the
        // centre. Loading it runs ItemListController.initialize(), which already
        // reads every active listing (user story #8, criterion 1).
        listView = Navigator.load(ItemListController.FXML_FILE, itemList);
        itemList.setOnItemSelected(this::showDetails);
        showList();
    }

    /** Task #103: a click on a card opens the details of that listing. */
    private void showDetails(Item item) {
        listContainer.getChildren().setAll(navigator.openItemDetail(item, this::showList));
    }

    private void showList() {
        listContainer.getChildren().setAll(listView);
    }

    private void refreshTopBar() {
        Optional<User> user = auth.currentUser();
        boolean loggedIn = user.isPresent();

        userName.setText(user.map(u -> u.getFirstName() + " " + u.getLastName()).orElse(""));
        Forms.setShown(userName, loggedIn);
        Forms.setShown(myRequestsButton, loggedIn);
        Forms.setShown(logoutButton, loggedIn);
        Forms.setShown(loginButton, !loggedIn);
        // Task #146: «Pubblica annuncio» stays enabled for everyone (user story
        // #145, criterion 1); onPublish decides what a click does.
    }

    /**
     * With a user logged in, the publish form (criterion 8); otherwise the
     * invitation to log in or to register (user story #145, criterion 2).
     */
    @FXML
    private void onPublish() {
        if (auth.isLoggedIn()) {
            navigator.openPublish(this::showItems);
        } else {
            navigator.openLoginInvite(LoginInviteController.PUBLISH_MESSAGE);
        }
    }

    /**
     * Task #125: «Le mie richieste» takes the place of the list, as the details
     * of a listing do (task #103); «Torna all'elenco» puts the list back.
     */
    @FXML
    private void onProfile() {
        showProfile();
    }

    private void showProfile() {
        listContainer.getChildren().setAll(navigator.openProfile(
                this::showList, this::showDetailsFromProfile, this::showItems));
    }

    private void showDetailsFromProfile(Item item) {
        listContainer.getChildren().setAll(navigator.openItemDetail(item, this::showProfile));
    }

    @FXML
    private void onMyRequests() {
        listContainer.getChildren().setAll(navigator.openMyRequests(this::showList));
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

    /** After a listing is published or deleted (task #182): read the list again, keeping the filters chosen. */
    private void showItems() {
        itemList.refresh();
    }
}
