package it.unicas.se.affittalo.gui;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.AvailabilityService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.MessageService;
import it.unicas.se.affittalo.service.SearchService;
import it.unicas.se.affittalo.service.UserRegistrationService;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

public class Navigator {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";
    private static final String STYLE_SHEET = FXML_FOLDER + "stile.css";

    private final Stage stage;
    private final Scene scene;
    private final PersistenceBootstrap bootstrap;

    // Task #188, criterion 4: one chat per user. The open chat windows, by the
    // id of the other user, so contacting them again brings the same window to
    // the front instead of opening a second one.
    private final Map<Long, Stage> openChats = new HashMap<>();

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

    /**
     * The main window: top bar (task #76) and, in the centre, the list of
     * listings with its filters (task #71). The list controller receives only
     * services, SearchService and CatalogService, never a repository.
     */
    public void showMain() {
        ItemListController itemList = new ItemListController(
                bootstrap.service(SearchService.class),
                bootstrap.service(CatalogService.class),
                bootstrap.service(AuthService.class),
                this::openAvailability);
        MainController controller = new MainController(bootstrap.service(AuthService.class), itemList, this);
        scene.setRoot(load("principale.fxml", controller));
    }

    public void showRegistration() {
        RegistrationController controller = new RegistrationController(
                bootstrap.service(UserRegistrationService.class),
                bootstrap.service(AuthService.class),
                bootstrap.service(CatalogService.class),
                this);
        scene.setRoot(load("registrazione.fxml", controller));
    }

    public void openPublish(Runnable afterPublish) {
        PublishController controller = new PublishController(
                bootstrap.service(ListingService.class),
                bootstrap.service(CatalogService.class),
                afterPublish);
        showPublishForm(controller, "Pubblica annuncio");
    }

    /**
     * Task #179 (user story #158): the same form of openPublish, filled with
     * the data of {@code item}. {@code afterSave} runs only if the changes
     * are saved; «Annulla» closes the window and nothing changes.
     */
    public void openEdit(Item item, Runnable afterSave) {
        PublishController controller = new PublishController(
                bootstrap.service(ListingService.class),
                bootstrap.service(CatalogService.class),
                item,
                afterSave);
        showPublishForm(controller, PublishController.EDIT_TITLE);
    }

    /** The window of pubblica.fxml, shared by openPublish and openEdit. */
    private void showPublishForm(PublishController controller, String title) {
        Stage form = new Stage();
        form.initOwner(stage);
        form.initModality(Modality.WINDOW_MODAL);
        form.setTitle(title);
        Scene formScene = new Scene(load("pubblica.fxml", controller));
        formScene.getStylesheets().add(styleSheet());
        form.setScene(formScene);
        form.showAndWait();
    }

    /**
     * The invitation to log in or to register (task #146, user story #145),
     * for a visitor who tries an action that needs an account. The window only
     * says what was picked; the screen is changed here, after it has closed,
     * as {@link LoginController} does for its own two buttons. Closed with the
     * X: nothing happens and the visitor is back where they were.
     */
    public void openLoginInvite(String message) {
        LoginInviteController controller = new LoginInviteController(message);
        Stage invite = new Stage();
        invite.initOwner(stage);
        invite.initModality(Modality.WINDOW_MODAL);
        invite.setTitle(LoginInviteController.WINDOW_TITLE);
        invite.setResizable(false);
        Scene inviteScene = new Scene(load(LoginInviteController.FXML_FILE, controller));
        inviteScene.getStylesheets().add(styleSheet());
        invite.setScene(inviteScene);
        invite.showAndWait();

        switch (controller.choice()) {
            case LOGIN -> showLogin();
            case REGISTER -> showRegistration();
            case NONE -> { }
        }
    }

    public void openAvailability(Item item) {
        AvailabilityController controller = new AvailabilityController(
                bootstrap.service(AvailabilityService.class), item);
        Stage form = new Stage();
        form.initOwner(stage);
        form.initModality(Modality.WINDOW_MODAL);
        form.setTitle("Disponibilità");
        Scene formScene = new Scene(load(AvailabilityController.FXML_FILE, controller));
        formScene.getStylesheets().add(styleSheet());
        form.setScene(formScene);
        form.showAndWait();
    }

    /**
     * The details of a listing (task #103). Not a window of its own: the main
     * window shows it in place of the list, and «Torna all'elenco» runs
     * {@code backToList}. No service is needed, so anyone can open it.
     */
    public Parent openItemDetail(Item item, Runnable backToList) {
        ItemDetailController controller = new ItemDetailController(item, photosOf(item));
        controller.setOnBack(backToList);
        Parent view = load(ItemDetailController.FXML_FILE, controller);
        addDetailActions(controller, item);
        return view;
    }

    public Parent openProfile(Runnable backToList, Consumer<Item> openItem, Runnable listingDeleted) {
        ProfileController controller = new ProfileController(
                bootstrap.service(AuthService.class), bootstrap.service(ListingService.class));
        controller.setOnBack(backToList);
        controller.setOnItemSelected(openItem);
        controller.setOnListingDeleted(listingDeleted);
        // Task #179: «Modifica» opens the form; after a save the profile shows «Modifiche salvate».
        controller.setOnEditListing(item -> openEdit(item, controller::listingSaved));
        Parent profile = load(ProfileController.FXML_FILE, controller);
        // Task #171: richieste.fxml is reused as it is, with its own controller,
        // so the column «Pagamento» and the button «Paga» of task #195 come into
        // the tab «Richieste inviate» unchanged. It is loaded at every opening of
        // the profile, so a request just sent is already there.
        controller.showSentRequests(load(MyRequestsController.FXML_FILE,
                new MyRequestsController(bootstrap.service(BookingService.class))));
        // Task #176: the requests received go in their own tab in the same way.
        controller.showReceivedRequests(load(ReceivedRequestsController.FXML_FILE,
                new ReceivedRequestsController(bootstrap.service(BookingService.class))));
        // Task #192: the list of chats. A double click opens the chat; when its
        // window is closed the list is read again, with the new unread counts.
        MyChatsController chats = new MyChatsController(bootstrap.service(MessageService.class));
        chats.setOnOpenChat(other -> openChat(other, null, chats::reload));
        controller.showMessages(load(MyChatsController.FXML_FILE, chats));
        return profile;
    }

    public Parent openPublicProfile(User owner, Runnable back, Consumer<Item> openItem) {
        PublicProfileController controller = new PublicProfileController(owner,
                bootstrap.service(ListingService.class), bootstrap.service(SearchService.class));
        controller.setOnBack(back);
        controller.setOnItemSelected(openItem);
        return load(PublicProfileController.FXML_FILE, controller);
    }

    private List<byte[]> photosOf(Item item) {
        try {
            return bootstrap.service(ListingService.class).photosOf(item);
        } catch (DatabaseUnavailableException unreachable) {
            return List.of();
        }
    }

    /**
     * The chat with {@code other} (task #188, user story #152), in a window of
     * its own that does not block the main window. {@code fromItem} is the
     * listing it is opened from («Contatta», task #189), or null.
     */
    public void openChat(User other, Item fromItem) {
        openChat(other, fromItem, () -> { });
    }

    /**
     * As {@link #openChat(User, Item)}; {@code onClose} runs when the window is
     * closed, so the list of chats of task #192 can read the unread counts again.
     */
    public void openChat(User other, Item fromItem, Runnable onClose) {
        if (!bootstrap.service(AuthService.class).isLoggedIn()) {
            openLoginInvite(MessageService.NOT_LOGGED_IN);
            return;
        }
        Stage already = openChats.get(other.getId());
        if (already != null) {
            // The window may have been opened from another page: whoever asks for
            // it now must be told too when it is closed.
            if (onClose != null) {
                already.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> onClose.run());
            }
            already.toFront();
            already.requestFocus();
            return;
        }
        ChatController controller = new ChatController(bootstrap.service(MessageService.class), other, fromItem);
        Stage chat = new Stage();
        chat.initOwner(stage);
        chat.setTitle(ChatController.windowTitle(other));
        Scene chatScene = new Scene(load(ChatController.FXML_FILE, controller));
        chatScene.getStylesheets().add(styleSheet());
        chat.setScene(chatScene);
        chat.setOnHidden(event -> {
            controller.stopRefreshing();
            openChats.remove(other.getId());
            if (onClose != null) {
                onClose.run();
            }
        });
        openChats.put(other.getId(), chat);
        chat.show();
        controller.startRefreshing();
    }

    public void openBookingRequest(Item item) {
        BookingRequestController controller = new BookingRequestController(
                bootstrap.service(BookingService.class), bootstrap.service(AvailabilityService.class), item);
        Stage form = new Stage();
        form.initOwner(stage);
        form.initModality(Modality.WINDOW_MODAL);
        form.setTitle("Richiedi noleggio");
        Scene formScene = new Scene(load(BookingRequestController.FXML_FILE, controller));
        formScene.getStylesheets().add(styleSheet());
        form.setScene(formScene);
        form.showAndWait();
    }

    private void addDetailActions(ItemDetailController controller, Item item) {
        Optional<User> user = bootstrap.service(AuthService.class).currentUser();
        if (ItemListController.isOwner(user, item)) {
            Button availability = new Button(ItemListController.AVAILABILITY_BUTTON);
            availability.getStyleClass().add("secondario");
            availability.setOnAction(event -> openAvailability(item));
            controller.addAction(availability);
            return;
        }
        Button request = new Button(BookingRequestController.REQUEST_BUTTON);
        request.getStyleClass().add("primario");
        // Task #146: «Richiedi» stays enabled for everyone (user story #145,
        // criterion 1). Without a login it opens the invitation to log in or to
        // register (criterion 3); after the login, the choice of the dates
        // (criterion 8). The user is read at the click, not when the page is built.
        request.setOnAction(event -> {
            if (bootstrap.service(AuthService.class).isLoggedIn()) {
                openBookingRequest(item);
            } else {
                openLoginInvite(LoginInviteController.REQUEST_MESSAGE);
            }
        });
        controller.addAction(request);
    }

    static Parent load(String fxmlFile, Object controller) {
        URL resource = Navigator.class.getResource(FXML_FOLDER + fxmlFile);
        if (resource == null) {
            throw new IllegalStateException("FXML file not found on the classpath: " + fxmlFile);
        }
        FXMLLoader loader = new FXMLLoader(resource);
        // The FXMLLoader finds the classes of the <?import?> lines (VBox, Label,
        // TableView, ...) with the "context class loader" of the current thread.
        // On macOS, once AWT has started (it does when a photo is resized while
        // publishing a listing, see PhotoFiles), the JavaFX events run on the
        // «AppKit Thread», whose context class loader is null: every FXML opened
        // afterwards failed with «Could not load scheda.fxml». Giving the loader
        // the class loader of the application makes it independent of the thread.
        loader.setClassLoader(Navigator.class.getClassLoader());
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

    /** The URL of stile.css; package-private so that the «Servizio non disponibile» screen uses it too. */
    static String styleSheet() {
        URL css = Navigator.class.getResource(STYLE_SHEET);
        if (css == null) {
            throw new IllegalStateException("stile.css not found on the classpath");
        }
        return css.toExternalForm();
    }
}
