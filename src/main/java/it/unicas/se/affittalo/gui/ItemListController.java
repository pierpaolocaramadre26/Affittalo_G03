package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.InvalidSearchException.Field;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchFilters;
import it.unicas.se.affittalo.service.SearchService;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;

public class ItemListController {

    static final String FXML_FILE = "elenco.fxml";

    static final String NO_RESULTS = "Nessun annuncio trovato";

    static final String ANY_CATEGORY = "Tutte le categorie";
    static final String ANY_CITY = "Tutte le città";

    static final String PRICE_NOT_A_NUMBER = "Inserisci un importo in euro, per esempio 12,50";

    static final String AVAILABILITY_BUTTON = "Disponibilità";

    static final String PLACEHOLDER_IMAGE = "segnaposto.png";

    @FXML
    private TextField keywordField;

    @FXML
    private ComboBox<Category> categoryBox;

    @FXML
    private ComboBox<City> cityBox;

    @FXML
    private DatePicker fromPicker;

    @FXML
    private DatePicker toPicker;

    /** «Prezzo minimo», next to «Prezzo massimo»: same format, € per day. */
    @FXML
    private TextField minPriceField;

    @FXML
    private TextField maxPriceField;

    @FXML
    private Label searchError;

    @FXML
    private Label countLabel;

    @FXML
    private ScrollPane cardScroll;

    @FXML
    private FlowPane cardPane;

    @FXML
    private Label emptyLabel;

    @FXML
    private HBox errorBox;

    @FXML
    private Label errorLabel;

    private final SearchService search;
    private final CatalogService catalog;
    private final AuthService auth;
    private final Consumer<Item> openAvailability;

    private final Map<Field, Control> searchFields = new EnumMap<>(Field.class);

    private Image placeholder;

    private Consumer<Item> itemSelected = item -> { };

    private boolean resetting;

    public ItemListController(SearchService search, CatalogService catalog, AuthService auth,
                              Consumer<Item> openAvailability) {
        this.search = search;
        this.catalog = catalog;
        this.auth = auth;
        this.openAvailability = openAvailability;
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

    @FXML
    private void initialize() {
        searchFields.put(Field.FROM, fromPicker);
        searchFields.put(Field.TO, toPicker);
        searchFields.put(Field.MIN_PRICE, minPriceField);
        searchFields.put(Field.MAX_PRICE, maxPriceField);
        // The dates can be typed (gg/mm/aaaa) as well as picked from the calendar.
        Forms.allowTypedDates(fromPicker, toPicker);
        emptyLabel.setText(NO_RESULTS);
        placeholder = loadPlaceholder();
        cardPane.prefWrapLengthProperty().bind(Bindings.createDoubleBinding(
                () -> cardScroll.getViewportBounds().getWidth(), cardScroll.viewportBoundsProperty()));
        setUpMenus();
        loadMenus();
        refresh();
    }

    public void refresh() {
        Forms.setShown(errorBox, false);
        clearSearchError();

        // The two prices are read the same way; a word in one of them is shown
        // under the filters with the red border on that field only.
        BigDecimal minPrice;
        try {
            minPrice = parseAmount(minPriceField.getText());
        } catch (NumberFormatException notANumber) {
            showSearchError(Field.MIN_PRICE, PRICE_NOT_A_NUMBER);
            return;
        }

        BigDecimal maxPrice;
        try {
            maxPrice = parseAmount(maxPriceField.getText());
        } catch (NumberFormatException notANumber) {
            showSearchError(Field.MAX_PRICE, PRICE_NOT_A_NUMBER);
            return;
        }

        List<Item> items;
        Map<Long, byte[]> covers;
        try {
            items = search.search(new SearchFilters(keywordField.getText(), fromPicker.getValue(),
                    toPicker.getValue(), minPrice, maxPrice, categoryBox.getValue(), cityBox.getValue()));
            covers = covers(items);
        } catch (InvalidSearchException invalid) {
            showSearchError(invalid.getField(), invalid.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            showUnavailable(unreachable);
            return;
        }
        Optional<User> user = auth.currentUser();
        // One card for every listing found.
        List<ItemCard> cards = new ArrayList<>();
        for (Item item : items) {
            cards.add(card(item, covers.get(item.getId()), isOwner(user, item)));
        }
        cardPane.getChildren().setAll(cards);

        boolean empty = items.isEmpty();
        Forms.setShown(cardScroll, !empty);
        Forms.setShown(emptyLabel, empty);
        countLabel.setText(describeCount(items.size()));
    }

    @FXML
    private void onResetFilters() {
        resetting = true;
        try {
            keywordField.clear();
            categoryBox.setValue(null);
            cityBox.setValue(null);
            fromPicker.setValue(null);
            toPicker.setValue(null);
            minPriceField.clear();
            maxPriceField.clear();
        } finally {
            resetting = false;
        }
        refresh();
    }

    @FXML
    private void onRetry() {
        if (categoryBox.getItems().isEmpty() || cityBox.getItems().isEmpty()) {
            loadMenus();
        }
        refresh();
    }

    /**
     * The cover thumbnails of all the cards, with one call to the service
     * (task #142): id of the listing → bytes of the thumbnail. A listing that
     * is not in the map has no photo, and {@link #card} gives it the
     * placeholder (criterion 7 of user story #141).
     *
     * <p>Called by {@link #refresh()} inside the same {@code try} as the
     * search: if the database is down while reading the covers, the screen
     * shows «Servizio non disponibile» and «Riprova» as for the search.
     */
    private Map<Long, byte[]> covers(List<Item> items) {
        return search.coverThumbnails(items);
    }

    private ItemCard card(Item item, byte[] cover, boolean owned) {
        ItemCard card = new ItemCard(item, ItemCard.toImage(cover, placeholder));
        card.setOnItemSelected(selected -> onItemSelected(selected));
        if (owned) {
            Button availability = new Button(AVAILABILITY_BUTTON);
            availability.getStyleClass().addAll("secondario", "pulsante-scheda");
            availability.setMaxWidth(Double.MAX_VALUE);
            availability.setOnAction(event -> openAvailability.accept(item));
            availability.setOnMouseClicked(click -> click.consume());
            card.addAction(availability);
        }
        return card;
    }

    private void onItemSelected(Item item) {
        itemSelected.accept(item);
    }

    private Image loadPlaceholder() {
        URL url = ItemListController.class.getResource(PLACEHOLDER_IMAGE);
        if (url == null) {
            return null;
        }
        return new Image(url.toExternalForm());
    }

    private void setUpMenus() {
        categoryBox.setPromptText(ANY_CATEGORY);
        cityBox.setPromptText(ANY_CITY);
        categoryBox.setButtonCell(promptCell(ANY_CATEGORY));
        cityBox.setButtonCell(promptCell(ANY_CITY));

        categoryBox.valueProperty().addListener((property, before, now) -> onFilterChanged());
        cityBox.valueProperty().addListener((property, before, now) -> onFilterChanged());
        keywordField.textProperty().addListener((property, before, now) -> onFilterChanged());
        fromPicker.valueProperty().addListener((property, before, now) -> onFilterChanged());
        toPicker.valueProperty().addListener((property, before, now) -> onFilterChanged());
        minPriceField.textProperty().addListener((property, before, now) -> onFilterChanged());
        maxPriceField.textProperty().addListener((property, before, now) -> onFilterChanged());
    }

    private void onFilterChanged() {
        if (!resetting) {
            refresh();
        }
    }

    private void loadMenus() {
        try {
            categoryBox.getItems().setAll(catalog.categories());
            cityBox.getItems().setAll(catalog.cities());
        } catch (DatabaseUnavailableException unreachable) {
            showUnavailable(unreachable);
        }
    }

    private void showSearchError(Field field, String message) {
        cardPane.getChildren().clear();
        Forms.setShown(cardScroll, false);
        Forms.setShown(emptyLabel, false);
        countLabel.setText("");
        // The field to mark in red, if the error belongs to one.
        Control control = null;
        if (field != null) {
            control = searchFields.get(field);
        }
        if (control != null && !control.getStyleClass().contains(Forms.ERROR_STYLE)) {
            control.getStyleClass().add(Forms.ERROR_STYLE);
        }
        Forms.showError(searchError, message);
    }

    private void clearSearchError() {
        Collection<Control> controls = searchFields.values();
        Forms.clearInvalid(controls);
        Forms.hideError(searchError);
    }

    private void showUnavailable(DatabaseUnavailableException unreachable) {
        cardPane.getChildren().clear();
        Forms.setShown(cardScroll, false);
        Forms.setShown(emptyLabel, false);
        countLabel.setText("");
        errorLabel.setText(unreachable.getMessage());
        Forms.setShown(errorBox, true);
    }

    private static <T> ListCell<T> promptCell(String prompt) {
        return new ListCell<>() {
            @Override
            protected void updateItem(T value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    // Nothing chosen: the hint is shown.
                    setText(prompt);
                } else {
                    setText(value.toString());
                }
            }
        };
    }

    static BigDecimal parseAmount(String text) {
        String trimmed = "";
        if (text != null) {
            trimmed = text.trim();
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        return new BigDecimal(trimmed.replace(',', '.'));
    }

    static boolean isOwner(Optional<User> user, Item item) {
        // Nobody logged in: cannot be the owner.
        if (user.isEmpty()) {
            return false;
        }
        User logged = user.get();
        // A user or an owner without an id cannot be compared.
        if (logged.getId() == null || item.getOwner() == null) {
            return false;
        }
        // Compared by id, not by object.
        return logged.getId().equals(item.getOwner().getId());
    }

    static String describeCount(int count) {
        if (count == 0) {
            return "Nessun annuncio";
        }
        if (count == 1) {
            return "1 annuncio";
        }
        return count + " annunci";
    }
}
