package it.unicas.se.affittalo.gui;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import it.unicas.se.affittalo.service.SearchService;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

public class ProfileController {

    static final String FXML_FILE = "profilo.fxml";

    static final String MY_LISTINGS_TAB = "I miei annunci";
    static final String SENT_REQUESTS_TAB = "Richieste inviate";
    static final String NO_LISTINGS = "Non hai ancora pubblicato annunci";
    static final String CANNOT_UNDO = "L'operazione non si può annullare.";
    static final String CHANGE_PHOTO = "Cambia foto";
    static final String PUBLISHED_ON = "Pubblicato il ";

    //Classe CSS della scheda selezionata (bordo colorato, vedi stile.css)
    static final String SELECTED_STYLE = "scheda-selezionata";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // Task #223: the photo, the initials shown without a photo, «Cambia foto»
    // and the message «Foto aggiornata».
    @FXML
    private ImageView photoView;

    @FXML
    private Label initialsLabel;

    @FXML
    private Button photoButton;

    @FXML
    private Label photoDoneLabel;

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

    //«I miei annunci»: le schede con la miniatura, come «Annunci attivi» del profilo pubblico
    @FXML
    private FlowPane cardPane;

    @FXML
    private Label emptyLabel;

    @FXML
    private Button editButton;

    @FXML
    private Button availabilityButton;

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
    private Consumer<Item> openAvailability = item -> { };

    //L'annuncio scelto con un clic: «Modifica», «Disponibilità» ed «Elimina» lavorano su questo
    private final ObjectProperty<Item> selected = new SimpleObjectProperty<>();

    //Legge le miniature; null = nessuna miniatura, solo l'immagine segnaposto
    private SearchService search;
    private Image placeholder;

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

    //Da chiamare prima di caricare profilo.fxml (lo fa Navigator)
    public void setSearchService(SearchService search) {
        this.search = search;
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

    /** What «Disponibilità» does with the selected listing (Navigator opens the window of the periods). */
    public void setOnOpenAvailability(Consumer<Item> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            openAvailability = item -> { };
        } else {
            openAvailability = handler;
        }
    }

    @FXML
    private void initialize() {
        showUser(auth.currentUser());

        placeholder = PublicProfileController.loadPlaceholder();
        //Pulsanti attivi solo con una scheda selezionata
        deleteButton.disableProperty().bind(selected.isNull());
        editButton.disableProperty().bind(selected.isNull());
        availabilityButton.disableProperty().bind(selected.isNull());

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

    /** «Cambia foto» (task #223, user story #219): the user chooses one JPG or PNG file. */
    @FXML
    private void onChangePhoto() {
        File chosen = photoChooser().showOpenDialog(photoButton.getScene().getWindow());
        //Finestra chiusa senza scegliere: non cambia niente
        if (chosen == null) {
            return;
        }
        changePhoto(chosen.toPath());
    }

    /** The window that chooses the file, with the same filter as the photos of a listing. */
    static FileChooser photoChooser() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(CHANGE_PHOTO);
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(PublishController.IMAGE_FILES, PublishController.EXTENSIONS));
        return chooser;
    }

    /**
     * Asks the service to save the photo. The new photo and «Foto aggiornata»
     * appear only after {@link AuthService#changeProfilePhoto} returns, i.e.
     * after the save in the database. If the file is refused or the database
     * does not answer, the message of the exception is shown in the red label
     * and the previous photo stays.
     */
    void changePhoto(Path file) {
        Forms.hideError(formError);
        Forms.hideError(photoDoneLabel);
        User updated;
        try {
            updated = auth.changeProfilePhoto(file);
        } catch (ListingException refused) {
            Forms.showError(formError, refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        PublicProfileController.showPhoto(updated, photoView, initialsLabel);
        Forms.showError(photoDoneLabel, AuthService.PHOTO_UPDATED);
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
        Item chosen = selected.get();
        if (chosen == null) {
            return;
        }
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        if (!Forms.confirm(deleteButton.getScene().getWindow(), confirmDelete(chosen), CANNOT_UNDO)) {
            return;
        }
        try {
            listings.delete(chosen);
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
        Item chosen = selected.get();
        if (chosen == null) {
            return;
        }
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        editListing.accept(chosen);
    }

    /**
     * «Disponibilità»: opens the availability periods of the selected listing,
     * the same window of the button in the listing details. The periods are not shown
     * on the cards, so the listings are not read again afterwards.
     */
    @FXML
    private void onAvailability() {
        Item chosen = selected.get();
        if (chosen == null) {
            return;
        }
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        openAvailability.accept(chosen);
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
            PublicProfileController.showPhoto(logged, photoView, initialsLabel);
        }

        nameLabel.setText(name);
        emailLabel.setText(email);
        cityLabel.setText(city);
        memberSinceLabel.setText(PublicProfileController.memberSince(registeredAt));
        Forms.setShown(memberSinceLabel, registeredAt != null);
    }

    /** One card as in the public profile, plus «Pubblicato il gg/mm/aaaa». */
    private ItemCard card(Item item, byte[] cover) {
        ItemCard card = new ItemCard(item, ItemCard.toImage(cover, placeholder));
        Label published = new Label(PUBLISHED_ON + formatDate(item.getPublishedAt()));
        published.getStyleClass().add("citta-scheda");
        card.addAction(published);
        card.setOnMouseClicked(click -> {
            if (click.getButton() != MouseButton.PRIMARY) {
                return;
            }
            //Un clic seleziona la scheda, due clic aprono l'annuncio
            if (click.getClickCount() == 2) {
                itemSelected.accept(item);
            } else {
                select(item);
            }
        });
        return card;
    }

    /** Selects a listing (null = none) and colours the border of its card. */
    void select(Item item) {
        selected.set(item);
        for (Node node : cardPane.getChildren()) {
            ItemCard card = (ItemCard) node;
            card.getStyleClass().remove(SELECTED_STYLE);
            if (card.getItem() == item) {
                card.getStyleClass().add(SELECTED_STYLE);
            }
        }
    }

    /** The listings shown, in the order of the cards (used by the tests). */
    List<Item> shownListings() {
        List<Item> shown = new ArrayList<>();
        for (Node node : cardPane.getChildren()) {
            shown.add(((ItemCard) node).getItem());
        }
        return shown;
    }

    private void reload() {
        Forms.hideError(formError);
        //Dopo ogni nuova lettura nessuna scheda è selezionata
        select(null);
        List<Item> mine = new ArrayList<>();
        Map<Long, byte[]> covers = new HashMap<>();
        try {
            mine = listings.myListings();
            //Miniature lette tutte insieme, come nel profilo pubblico
            if (search != null) {
                covers = search.coverThumbnails(mine);
            }
        } catch (NotLoggedInException nobody) {
            //Nessuno ha fatto l'accesso: nessuna scheda e nessun messaggio
        } catch (DatabaseUnavailableException unreachable) {
            mine = new ArrayList<>();
            Forms.showError(formError, unreachable.getMessage());
        }
        //Una scheda per ogni annuncio, nell'ordine del servizio
        List<ItemCard> cards = new ArrayList<>();
        for (Item item : mine) {
            cards.add(card(item, covers.get(item.getId())));
        }
        cardPane.getChildren().setAll(cards);
        //«Non hai ancora pubblicato annunci» solo senza schede e senza errori
        Forms.setShown(emptyLabel, mine.isEmpty() && !formError.isVisible());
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
