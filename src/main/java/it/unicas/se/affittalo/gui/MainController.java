package it.unicas.se.affittalo.gui;

import java.util.Optional;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;

public class MainController {

    @FXML
    private Hyperlink userName;

    // Task #216: the round photo next to the name, or the initials if there is no photo.
    @FXML
    private ImageView userPhoto;

    @FXML
    private Label userInitials;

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
        itemList.setOnItemSelected(item -> showDetails(item));
        navigator.setOnOwnerSelected((owner, details) -> showOwner(owner, details));
        // Task #213: a listing deleted by the administrator, back to the updated list.
        navigator.setOnListingDeleted(() -> {
            showItems();
            showList();
        });
        showList();
    }

    /** Task #103: a click on a card opens the details of that listing. */
    private void showDetails(Item item) {
        listContainer.getChildren().setAll(navigator.openItemDetail(item, () -> showList()));
    }

    private void showList() {
        // Back from the profile the photo may have changed: the pill shows the new one.
        refreshTopBar();
        listContainer.getChildren().setAll(listView);
    }

    private void refreshTopBar() {
        Optional<User> user = auth.currentUser();
        boolean loggedIn = user.isPresent();

        // First and last name of the logged-in user; empty if nobody is logged in.
        String name = "";
        if (user.isPresent()) {
            name = user.get().getFirstName() + " " + user.get().getLastName();
        }
        userName.setText(name);
        if (user.isPresent()) {
            PublicProfileController.showPhoto(user.get(), userPhoto, userInitials);
        }
        Forms.setShown(userName, loggedIn);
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
            navigator.openPublish(() -> showItems());
        } else {
            navigator.openLoginInvite(LoginInviteController.PUBLISH_MESSAGE);
        }
    }

    /**
     * Task #169: a click on the name opens «Il mio profilo» in place of the
     * list. Since task #171 the requests sent are a tab of the profile, so the
     * top bar has no «Le mie richieste» button any more (user story #156,
     * criterion 8).
     */
    @FXML
    private void onProfile() {
        showProfile();
    }

    private void showProfile() {
        listContainer.getChildren().setAll(navigator.openProfile(
                () -> showList(), item -> showDetailsFromProfile(item), () -> showItems()));
    }

    private void showDetailsFromProfile(Item item) {
        listContainer.getChildren().setAll(navigator.openItemDetail(item, () -> showProfile()));
    }

    /**
     * Task #184 (user story #157). The owner's name was clicked in the details
     * {@code details}: their public profile takes the place of the details and
     * «Indietro» puts the same details back (criterion 9). If the owner is the
     * user logged in, «Il mio profilo» opens instead (criterion 8). A listing
     * opened from the public profile goes back to that profile.
     */
    private void showOwner(User owner, Parent details) {
        if (Navigator.isSelf(auth.currentUser(), owner)) {
            showProfile();
            return;
        }
        Runnable backToDetails = () -> listContainer.getChildren().setAll(details);
        listContainer.getChildren().setAll(navigator.openPublicProfile(owner, backToDetails,
                item -> showDetailsFromOwner(item, owner, details)));
    }

    /** A listing opened from the public profile: «Torna all'elenco» goes back to that profile. */
    private void showDetailsFromOwner(Item item, User owner, Parent details) {
        listContainer.getChildren().setAll(navigator.openItemDetail(item, () -> showOwner(owner, details)));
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
