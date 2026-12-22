package it.unicas.se.affittalo.gui;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.AvailabilityService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.MessageService;
import it.unicas.se.affittalo.service.ReviewService;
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

    /** The button of the administrator in the details of a listing (task #213). */
    static final String DELETE_BUTTON = "Elimina";

    private final Stage stage;
    private final Scene scene;
    private final PersistenceBootstrap bootstrap;

    // Task #188, criterion 4: one chat per user. The open chat windows, by the
    // id of the other user, so contacting them again brings the same window to
    // the front instead of opening a second one.
    private final Map<Long, Stage> openChats = new HashMap<>();

    // Task #184: what the main window does when the owner's name is clicked in
    // the details of a listing. It gets the owner and the details view, so the
    // public profile's «Indietro» can put back the very same details.
    private BiConsumer<User, Parent> ownerSelected = (owner, details) -> { };

    // Task #213: what the main window does after an administrator has deleted
    // a listing from its details: read the list again and show it.
    private Runnable listingDeleted = () -> { };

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
                bootstrap.service(CatalogService.class));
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
        controller.setOnOwnerSelected(owner -> ownerSelected.accept(owner, view));
        addDetailActions(controller, item);
        return view;
    }

    /** Task #184: set once by MainController, used by every details view opened afterwards. */
    public void setOnOwnerSelected(BiConsumer<User, Parent> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            ownerSelected = (owner, details) -> { };
        } else {
            ownerSelected = handler;
        }
    }

    /** Task #213: set once by MainController; runs after an administrator has deleted a listing from its details. */
    public void setOnListingDeleted(Runnable handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            listingDeleted = () -> { };
        } else {
            listingDeleted = handler;
        }
    }

    public Parent openProfile(Runnable backToList, Consumer<Item> openItem, Runnable listingDeleted) {
        ProfileController controller = new ProfileController(
                bootstrap.service(AuthService.class), bootstrap.service(ListingService.class));
        controller.setOnBack(backToList);
        controller.setOnItemSelected(openItem);
        controller.setOnListingDeleted(listingDeleted);
        // Task #179: «Modifica» opens the form; after a save the profile shows «Modifiche salvate».
        controller.setOnEditListing(item -> openEdit(item, controller::listingSaved));
        //«Disponibilità»: la stessa finestra che si apre dal dettaglio dell'annuncio
        controller.setOnOpenAvailability(item -> openAvailability(item));
        //Miniature delle schede di «I miei annunci»
        controller.setSearchService(bootstrap.service(SearchService.class));
        Parent profile = load(ProfileController.FXML_FILE, controller);
        //Sezione «Le mie recensioni» sotto i dati dell'utente
        controller.showMyReviews(bootstrap.service(ReviewService.class));
        // Task #171: richieste.fxml is reused as it is, with its own controller,
        // so the column «Pagamento» and the button «Paga» of task #195 come into
        // the tab «Richieste inviate» unchanged. It is loaded at every opening of
        // the profile, so a request just sent is already there.
        // Task #209: both tabs get ReviewService too, for «Recensisci».
        MyRequestsController sent = new MyRequestsController(bootstrap.service(BookingService.class),
                bootstrap.service(ReviewService.class));
        //Doppio clic su una richiesta inviata: si apre l'articolo, come da «I miei annunci»
        sent.setOnItemSelected(openItem);
        controller.showSentRequests(load(MyRequestsController.FXML_FILE, sent));
        // Task #176: the requests received go in their own tab in the same way.
        ReceivedRequestsController received = new ReceivedRequestsController(
                bootstrap.service(BookingService.class), bootstrap.service(ReviewService.class));
        //Doppio clic su una richiesta ricevuta: si apre l'articolo
        received.setOnItemSelected(openItem);
        controller.showReceivedRequests(load(ReceivedRequestsController.FXML_FILE, received));
        // Task #192: the list of chats. A double click opens the chat; when its
        // window is closed the list is read again, with the new unread counts.
        MyChatsController chats = new MyChatsController(bootstrap.service(MessageService.class));
        chats.setOnOpenChat(other -> openChat(other, null, () -> chats.reload()));
        controller.showMessages(load(MyChatsController.FXML_FILE, chats));
        return profile;
    }

    public Parent openPublicProfile(User owner, Runnable back, Consumer<Item> openItem) {
        // Task #209: ReviewService for the section «Recensioni».
        PublicProfileController controller = new PublicProfileController(owner,
                bootstrap.service(ListingService.class), bootstrap.service(SearchService.class),
                bootstrap.service(ReviewService.class));
        controller.setOnBack(back);
        controller.setOnItemSelected(openItem);
        // Task #189: «Contatta» on someone else's profile only (criterion 2).
        // Opened from a profile there is no listing, so the field starts empty.
        if (!isSelf(bootstrap.service(AuthService.class).currentUser(), owner)) {
            controller.setOnContact(() -> contact(owner, null));
        }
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
            openLoginInvite(LoginInviteController.CONTACT_MESSAGE);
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
        List<Button> actions = detailActions(user, item,
                () -> openAvailability(item),
                () -> {
                    // Task #146: «Richiedi» stays enabled for everyone (user story #145,
                    // criterion 1). Without a login it opens the invitation to log in or to
                    // register (criterion 3); after the login, the choice of the dates
                    // (criterion 8). The user is read at the click, not when the page is built.
                    if (bootstrap.service(AuthService.class).isLoggedIn()) {
                        openBookingRequest(item);
                    } else {
                        openLoginInvite(LoginInviteController.REQUEST_MESSAGE);
                    }
                },
                () -> contact(item.getOwner(), item));
        for (Button action : actions) {
            controller.addAction(action);
        }
        // Task #213: after the buttons of everybody, «Elimina» for the administrator.
        if (canDeleteAsAdministrator(user, item)) {
            Button delete = button(DELETE_BUTTON, "secondario", () -> deleteFromDetails(controller, item));
            delete.getStyleClass().add("pericolo");
            controller.addAction(delete);
        }
    }

    /**
     * True if the details of the listing show «Elimina» (task #213, user story
     * #161): only to an administrator, on a listing of somebody else that is
     * not deleted yet. On their own listings the administrator is an owner
     * like the others, and deletes them from «I miei annunci». Static and
     * package-private so the tests can check every case, as detailActions.
     */
    static boolean canDeleteAsAdministrator(Optional<User> user, Item item) {
        if (user.isEmpty() || !user.get().isAdministrator()) {
            return false;
        }
        return !ItemListController.isOwner(user, item) && !item.isDeleted();
    }

    /**
     * «Elimina» in the details of a listing (task #213, user story #161): asks
     * for the same confirmation as «I miei annunci» and, only if the
     * administrator answers OK, asks the service to delete the listing.
     * «Annuncio eliminato» appears after {@link ListingService#delete} returns,
     * i.e. after the commit; then the main window shows the updated list. If
     * the service refuses or the database does not answer, the message of the
     * exception is shown in the page, which stays open.
     */
    private void deleteFromDetails(ItemDetailController controller, Item item) {
        controller.hideError();
        if (!Forms.confirm(stage, ProfileController.confirmDelete(item), ProfileController.CANNOT_UNDO)) {
            return;
        }
        try {
            bootstrap.service(ListingService.class).delete(item);
        } catch (ListingException refused) {
            controller.showError(refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            controller.showError(unreachable.getMessage());
            return;
        }
        Forms.inform(stage, ListingService.DELETED,
                "L'annuncio «" + item.getTitle() + "» non è più visibile nell'elenco.");
        listingDeleted.run();
    }

    /**
     * The buttons under the details of a listing. The owner gets
     * «Disponibilità»; everybody else, logged in or not, «Richiedi» and, since
     * task #189, «Contatta» (user story #152, criteria 1 and 2). Static and
     * package-private so the tests can check the three cases (visitor, owner,
     * other user) without a running application.
     */
    static List<Button> detailActions(Optional<User> user, Item item, Runnable availability,
                                      Runnable request, Runnable contact) {
        if (ItemListController.isOwner(user, item)) {
            return List.of(button(ItemListController.AVAILABILITY_BUTTON, "secondario", availability));
        }
        return List.of(button(BookingRequestController.REQUEST_BUTTON, "primario", request),
                button(ChatController.CONTACT_BUTTON, "secondario", contact));
    }

    private static Button button(String text, String style, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add(style);
        button.setOnAction(event -> action.run());
        return button;
    }

    /**
     * «Contatta» (task #189). Like «Richiedi», the user is read at the click:
     * without a login, the invitation with «Solo gli utenti registrati possono
     * contattare un proprietario» (criterion 3); otherwise the chat with the
     * owner, the same window if it is already open (criterion 4).
     */
    private void contact(User owner, Item fromItem) {
        if (bootstrap.service(AuthService.class).isLoggedIn()) {
            openChat(owner, fromItem);
        } else {
            openLoginInvite(LoginInviteController.CONTACT_MESSAGE);
        }
    }

    /** True if {@code other} is the user logged in. */
    static boolean isSelf(Optional<User> user, User other) {
        if (user.isEmpty() || other == null || other.getId() == null) {
            return false;
        }
        return other.getId().equals(user.get().getId());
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
