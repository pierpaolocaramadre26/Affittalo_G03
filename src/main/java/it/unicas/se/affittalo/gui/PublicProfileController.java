package it.unicas.se.affittalo.gui;

import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
        back = handler == null ? () -> { } : handler;
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        itemSelected = handler == null ? item -> { } : handler;
    }

    public void setOnContact(Runnable handler) {
        contact = handler;
    }

    @FXML
    private void initialize() {
        Forms.setShown(contactButton, contact != null);
        nameLabel.setText(fullName(owner));
        cityLabel.setText(owner.getCity() == null ? "" : owner.getCity().toString());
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
            cardPane.getChildren().setAll(active.stream()
                    .map(item -> card(item, covers.get(item.getId())))
                    .toList());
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
        return url == null ? null : new Image(url.toExternalForm());
    }

    static String fullName(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }

    static String memberSince(LocalDateTime registeredAt) {
        return registeredAt == null ? "" : MEMBER_SINCE + DATE.format(registeredAt);
    }
}
