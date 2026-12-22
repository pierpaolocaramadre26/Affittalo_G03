package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;

/**
 * The details of a listing (user story #97, task #102): every field of the
 * item, readable by anyone, logged in or not.
 *
 * <p>The controller receives the item only, no service: the item arrives from
 * the list with owner, category and city already loaded, so the screen needs
 * neither the database nor a logged user.
 *
 * <p>{@link #actionBox} is the place for the buttons «Disponibilità» (user
 * story #4) and «Richiedi» (user story #14), added by the tasks that need them.
 *
 * <p>Task #103: the screen takes the place of the list in the main window;
 * «Torna all'elenco» runs the handler given with {@link #setOnBack}.
 */
public class ItemDetailController {

    static final String FXML_FILE = "scheda.fxml";

    static final String NO_DESCRIPTION = "Nessuna descrizione";

    static final String PREVIOUS_PHOTO = "‹";
    static final String NEXT_PHOTO = "›";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private Label titleLabel;

    @FXML
    private Label descriptionLabel;

    @FXML
    private Label categoryLabel;

    @FXML
    private Label cityLabel;

    @FXML
    private Label priceLabel;

    @FXML
    private Label depositLabel;

    @FXML
    private Hyperlink ownerLabel;

    @FXML
    private Label publishedLabel;

    // Task #213: why the administrator could not delete the listing.
    @FXML
    private Label formError;

    @FXML
    private HBox actionBox;

    @FXML
    private ImageView galleryImage;

    @FXML
    private Button previousButton;

    @FXML
    private Button nextButton;

    @FXML
    private Label positionLabel;

    private final Item item;
    private final List<byte[]> photos;
    private final List<Image> images = new ArrayList<>();

    private int current;

    /** What «Torna all'elenco» does (task #103): put the list back, as it was left. */
    private Runnable back = () -> { };

    // Task #184: what to do when the owner's name is clicked. Set by Navigator;
    // the details do not know where the public profile is shown.
    private Consumer<User> ownerSelected = owner -> { };

    public ItemDetailController(Item item) {
        this(item, List.of());
    }

    public ItemDetailController(Item item, List<byte[]> photos) {
        this.item = item;
        // A read-only copy: the screen never changes the photos it was given.
        if (photos == null) {
            this.photos = List.of();
        } else {
            this.photos = List.copyOf(photos);
        }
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

    public void setOnOwnerSelected(Consumer<User> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            ownerSelected = owner -> { };
        } else {
            ownerSelected = handler;
        }
    }

    public void addAction(Node action) {
        actionBox.getChildren().add(action);
    }

    /** Task #213: the message of an action that failed, in red above the buttons. */
    void showError(String message) {
        Forms.showError(formError, message);
    }

    void hideError() {
        Forms.hideError(formError);
    }

    @FXML
    private void initialize() {
        titleLabel.setText(item.getTitle());
        descriptionLabel.setText(describe(item.getDescription()));
        categoryLabel.setText(item.getCategory().toString());
        cityLabel.setText(item.getCity().toString());
        priceLabel.setText(formatPricePerDay(item.getPricePerDay()));
        depositLabel.setText(formatEuro(item.getDeposit()));
        ownerLabel.setText(ownerName(item.getOwner()));
        publishedLabel.setText(formatDate(item.getPublishedAt()));
        loadGallery();
    }

    @FXML
    private void onBack() {
        back.run();
    }

    /** User story #157, criterion 1: the owner's name opens their profile. */
    @FXML
    private void onOwner() {
        ownerSelected.accept(item.getOwner());
    }

    @FXML
    private void onPrevious() {
        if (current > 0) {
            current--;
            showPhoto();
        }
    }

    @FXML
    private void onNext() {
        if (current < images.size() - 1) {
            current++;
            showPhoto();
        }
    }

    private void loadGallery() {
        Image placeholder = loadPlaceholder();
        for (byte[] photo : photos) {
            images.add(ItemCard.toImage(photo, placeholder));
        }
        if (images.isEmpty()) {
            images.add(placeholder);
        }
        current = 0;
        showPhoto();
    }

    private void showPhoto() {
        galleryImage.setImage(images.get(current));
        boolean several = images.size() > 1;
        Forms.setShown(previousButton, several);
        Forms.setShown(nextButton, several);
        Forms.setShown(positionLabel, several);
        positionLabel.setText(describePosition(current, images.size()));
        previousButton.setDisable(current == 0);
        nextButton.setDisable(current == images.size() - 1);
    }

    private static Image loadPlaceholder() {
        URL url = ItemDetailController.class.getResource(ItemListController.PLACEHOLDER_IMAGE);
        if (url == null) {
            return null;
        }
        return new Image(url.toExternalForm());
    }

    static String describePosition(int index, int total) {
        return (index + 1) + " di " + total;
    }

    static String describe(String description) {
        if (description == null || description.isBlank()) {
            return NO_DESCRIPTION;
        }
        return description;
    }

    /** Same format as the amounts of the list: «12,50 €». */
    static String formatEuro(BigDecimal amount) {
        return ItemCard.formatEuro(amount);
    }

    static String formatPricePerDay(BigDecimal amount) {
        return ItemCard.formatPricePerDay(amount);
    }

    static String ownerName(User owner) {
        return owner.getFirstName() + " " + owner.getLastName();
    }

    static String formatDate(LocalDateTime when) {
        if (when == null) {
            return "";
        }
        return DATE.format(when);
    }
}
