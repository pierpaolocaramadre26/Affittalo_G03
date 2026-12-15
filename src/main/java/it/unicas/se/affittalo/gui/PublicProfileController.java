package it.unicas.se.affittalo.gui;

import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;

public class PublicProfileController {

    static final String FXML_FILE = "profilo-pubblico.fxml";

    static final String NO_LISTINGS = "Nessun annuncio pubblicato";
    static final String MEMBER_SINCE = "Iscritto dal ";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private Label nameLabel;

    @FXML
    private Label cityLabel;

    @FXML
    private Label memberSinceLabel;

    @FXML
    private FlowPane cardPane;

    @FXML
    private Label emptyLabel;

    @FXML
    private Label formError;

    @FXML
    private Button contactButton;

    // Task #189: what «Contatta» does. Null keeps the button hidden: Navigator
    // leaves it null on the user's own profile (user story #152, criterion 2).
    private Runnable contact;

    private final User owner;
    private final ListingService listings;
    private final SearchService search;

    private Runnable back = () -> { };
    private Consumer<Item> itemSelected = item -> { };
    private Image placeholder;

    public PublicProfileController(User owner, ListingService listings, SearchService search) {
        this.owner = owner;
        this.listings = listings;
        this.search = search;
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

    public void setOnContact(Runnable handler) {
        contact = handler;
    }

    @FXML
    private void initialize() {
        Forms.setShown(contactButton, contact != null);
        nameLabel.setText(fullName(owner));
        if (owner.getCity() == null) {
            cityLabel.setText("");
        } else {
            cityLabel.setText(owner.getCity().toString());
        }
        memberSinceLabel.setText(memberSince(owner.getRegisteredAt()));
        Forms.setShown(memberSinceLabel, owner.getRegisteredAt() != null);
        placeholder = loadPlaceholder();
        reload();
    }

    @FXML
    private void onContact() {
        if (contact != null) {
            contact.run();
        }
    }

    @FXML
    private void onBack() {
        back.run();
    }

    private void reload() {
        Forms.hideError(formError);
        try {
            List<Item> active = listings.activeListingsOf(owner);
            Map<Long, byte[]> covers = search.coverThumbnails(active);
            // One card for every active listing of the owner.
            List<ItemCard> cards = new ArrayList<>();
            for (Item item : active) {
                cards.add(card(item, covers.get(item.getId())));
            }
            cardPane.getChildren().setAll(cards);
            Forms.setShown(emptyLabel, active.isEmpty());
        } catch (DatabaseUnavailableException unreachable) {
            cardPane.getChildren().clear();
            Forms.setShown(emptyLabel, false);
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    private ItemCard card(Item item, byte[] cover) {
        ItemCard card = new ItemCard(item, ItemCard.toImage(cover, placeholder));
        card.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2) {
                itemSelected.accept(item);
            }
        });
        return card;
    }

    private static Image loadPlaceholder() {
        URL url = PublicProfileController.class.getResource(ItemListController.PLACEHOLDER_IMAGE);
        if (url == null) {
            return null;
        }
        return new Image(url.toExternalForm());
    }

    static String fullName(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }

    static String memberSince(LocalDateTime registeredAt) {
        if (registeredAt == null) {
            return "";
        }
        return MEMBER_SINCE + DATE.format(registeredAt);
    }
}
