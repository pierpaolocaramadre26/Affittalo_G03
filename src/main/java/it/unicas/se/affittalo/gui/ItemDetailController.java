package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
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
    private Label ownerLabel;

    @FXML
    private Label publishedLabel;

    @FXML
    private HBox actionBox;

    private final Item item;

    /** What «Torna all'elenco» does (task #103): put the list back, as it was left. */
    private Runnable back = () -> { };

    public ItemDetailController(Item item) {
        this.item = item;
    }

    public void setOnBack(Runnable handler) {
        back = handler == null ? () -> { } : handler;
    }

    public void addAction(Node action) {
        actionBox.getChildren().add(action);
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
    }

    @FXML
    private void onBack() {
        back.run();
    }

    static String describe(String description) {
        return description == null || description.isBlank() ? NO_DESCRIPTION : description;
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
        return when == null ? "" : DATE.format(when);
    }
}
