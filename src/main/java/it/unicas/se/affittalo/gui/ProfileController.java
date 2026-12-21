package it.unicas.se.affittalo.gui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public class ProfileController {

    static final String FXML_FILE = "profilo.fxml";

    static final String MY_LISTINGS_TAB = "I miei annunci";
    static final String SENT_REQUESTS_TAB = "Richieste inviate";
    static final String NO_LISTINGS = "Non hai ancora pubblicato annunci";
    static final String CANNOT_UNDO = "L'operazione non si può annullare.";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private Label nameLabel;

    @FXML
    private Label emailLabel;

    @FXML
    private Label cityLabel;

    @FXML
    private Label memberSinceLabel;

    //Sezione «Le mie recensioni»: voto medio ed elenco che scorre in un'altezza fissa
    @FXML
    private Label ratingLabel;

    @FXML
    private ScrollPane reviewScroll;

    @FXML
    private VBox reviewList;

    @FXML
    private Label reviewError;

    @FXML
    private TabPane profileTabs;

    @FXML
    private Tab myListingsTab;

    @FXML
    private Tab sentRequestsTab;

    @FXML
    private VBox sentRequestsBox;

    @FXML
    private Tab receivedRequestsTab;

    @FXML
    private VBox receivedRequestsBox;

    @FXML
    private Tab messagesTab;

    @FXML
    private VBox messagesBox;

    @FXML
    private TableView<Item> listingTable;

    @FXML
    private TableColumn<Item, String> titleColumn;

    @FXML
    private TableColumn<Item, String> priceColumn;

    @FXML
    private TableColumn<Item, String> publishedColumn;

    @FXML
    private Button editButton;

    @FXML
    private Button deleteButton;

    @FXML
    private Label doneLabel;

    @FXML
    private Label formError;

    private final AuthService auth;
    private final ListingService listings;

    private Runnable back = () -> { };
    private Consumer<Item> itemSelected = item -> { };
    private Runnable listingDeleted = () -> { };
    private Consumer<Item> editListing = item -> { };

    public ProfileController(AuthService auth, ListingService listings) {
        this.auth = auth;
        this.listings = listings;
    }

    public void setOnBack(Runnable handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            back = () -> { };
        } else {
            back = handler;
        }
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            itemSelected = item -> { };
        } else {
            itemSelected = handler;
        }
    }

    /** Runs after a listing has been deleted or changed: the main window reads its list again. */
    public void setOnListingDeleted(Runnable handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            listingDeleted = () -> { };
        } else {
            listingDeleted = handler;
        }
    }

    /** Task #179: what «Modifica» does with the selected listing (Navigator opens the form). */
    public void setOnEditListing(Consumer<Item> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            editListing = item -> { };
        } else {
            editListing = handler;
        }
    }

    @FXML
    private void initialize() {
        showUser(auth.currentUser());

        titleColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(row.getValue().getTitle()));
        priceColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                ItemCard.formatEuro(row.getValue().getPricePerDay())));
        publishedColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                formatDate(row.getValue().getPublishedAt())));
        listingTable.setPlaceholder(new Label(NO_LISTINGS));
        // Columns as wide as their text, horizontal scroll bar if they do not fit.
        Forms.fitColumnsToContent(listingTable);
        listingTable.setRowFactory(table -> doubleClickRow());
        deleteButton.disableProperty().bind(listingTable.getSelectionModel().selectedItemProperty().isNull());
        editButton.disableProperty().bind(listingTable.getSelectionModel().selectedItemProperty().isNull());

        reload();
    }

    /**
     * Task #171: puts the table of the requests sent (richieste.fxml, loaded by
     * Navigator) in the tab «Richieste inviate», taking all the height of the tab.
     */
    public void showSentRequests(Parent requests) {
        VBox.setVgrow(requests, Priority.ALWAYS);
        sentRequestsBox.getChildren().setAll(requests);
    }

    /**
     * Task #176: puts the requests received (richieste-ricevute.fxml, loaded
     * by Navigator) in the tab «Richieste ricevute», as for the requests sent.
     */
    public void showReceivedRequests(Parent requests) {
        VBox.setVgrow(requests, Priority.ALWAYS);
        receivedRequestsBox.getChildren().setAll(requests);
    }

    /**
     * Task #192: puts the list of chats (messaggi.fxml, loaded by Navigator)
     * in the tab «Messaggi», as for the requests.
     */
    public void showMessages(Parent chats) {
        VBox.setVgrow(chats, Priority.ALWAYS);
        messagesBox.getChildren().setAll(chats);
    }

    /**
     * «Le mie recensioni»: the same section of the public profile (task #209),
     * for the logged user. Navigator calls it after loading profilo.fxml.
     */
    public void showMyReviews(ReviewService reviews) {
        Optional<User> user = auth.currentUser();
        //Nessuno ha fatto l'accesso: la sezione resta vuota
        if (user.isEmpty()) {
            return;
        }
        Forms.hideError(reviewError);
        try {
            //Riga del voto medio, es. «4,5 ★ (12 recensioni)» o «Nessuna recensione»
            ratingLabel.setText(reviews.ratingLineOf(user.get()));
            //Un riquadro per recensione, dalla più recente, come nel profilo pubblico
            List<VBox> boxes = new ArrayList<>();
            for (Review review : reviews.reviewsOf(user.get())) {
                boxes.add(PublicProfileController.reviewBox(review));
            }
            reviewList.getChildren().setAll(boxes);
            //Senza recensioni l'area che scorre non si mostra
            Forms.setShown(reviewScroll, !boxes.isEmpty());
        } catch (DatabaseUnavailableException unreachable) {
            //Database irraggiungibile: messaggio rosso nella sezione, il resto del profilo resta
            ratingLabel.setText("");
            reviewList.getChildren().clear();
            Forms.setShown(reviewScroll, false);
            Forms.showError(reviewError, unreachable.getMessage());
        }
    }

    @FXML
    private void onBack() {
        back.run();
    }

    /**
     * «Elimina» (task #182, user story #159): asks for a confirmation and, only
     * if the user answers OK, asks the service to delete the selected listing.
     * «Annuncio eliminato» appears after {@link ListingService#delete} returns,
     * i.e. after the commit. If the service refuses or the database does not
     * answer, the message of the exception is shown and the table is left as it
     * was, because the listing has not changed.
     */
    @FXML
    private void onDelete() {
        Item selected = listingTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        if (!Forms.confirm(listingTable.getScene().getWindow(), confirmDelete(selected), CANNOT_UNDO)) {
            return;
        }
        try {
            listings.delete(selected);
        } catch (ListingException refused) {
            Forms.showError(formError, refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        reload();
        Forms.showError(doneLabel, ListingService.DELETED);
        listingDeleted.run();
    }

    /**
     * «Modifica» (task #179, user story #158, criterion 1): opens the publish
     * form with the data of the selected listing. If the user saves,
     * {@link #listingSaved()} runs; with «Annulla» nothing changes (criterion 5).
     */
    @FXML
    private void onEdit() {
        Item selected = listingTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        editListing.accept(selected);
    }

    /**
     * Task #179, criterion 7: called by the form only after the changes are
     * saved in the database. The table is read again, so it shows the new
     * data, then «Modifiche salvate» appears and the main list is read again.
     */
    public void listingSaved() {
        reload();
        Forms.showError(doneLabel, ListingService.CHANGES_SAVED);
        listingDeleted.run();
    }

    private void showUser(Optional<User> user) {
        // Starting values: nobody logged in, the labels stay empty.
        String name = "";
        String email = "";
        String city = "";
        LocalDateTime registeredAt = null;

        if (user.isPresent()) {
            User logged = user.get();
            name = PublicProfileController.fullName(logged);
            if (logged.getEmail() != null) {
                email = logged.getEmail();
            }
            if (logged.getCity() != null) {
                city = logged.getCity().toString();
            }
            registeredAt = logged.getRegisteredAt();
        }

        nameLabel.setText(name);
        emailLabel.setText(email);
        cityLabel.setText(city);
        memberSinceLabel.setText(PublicProfileController.memberSince(registeredAt));
        Forms.setShown(memberSinceLabel, registeredAt != null);
    }

    private TableRow<Item> doubleClickRow() {
        TableRow<Item> row = new TableRow<>();
        row.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2 && !row.isEmpty()) {
                itemSelected.accept(row.getItem());
            }
        });
        return row;
    }

    private void reload() {
        Forms.hideError(formError);
        try {
            listingTable.getItems().setAll(listings.myListings());
        } catch (NotLoggedInException nobody) {
            listingTable.getItems().clear();
        } catch (DatabaseUnavailableException unreachable) {
            listingTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /** The question of the confirmation window; {@link #CANNOT_UNDO} follows it. */
    static String confirmDelete(Item item) {
        return "Eliminare l'annuncio «" + item.getTitle() + "»?";
    }

    static String formatDate(LocalDateTime when) {
        if (when == null) {
            return "";
        }
        return DATE.format(when);
    }
}
