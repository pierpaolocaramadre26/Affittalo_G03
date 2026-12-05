package it.unicas.se.affittalo.gui;

import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;

public class ItemListController {

    static final String FXML_FILE = "elenco.fxml";

    static final String NO_RESULTS = "Nessun annuncio trovato";

    static final String ANY_CATEGORY = "Tutte le categorie";
    static final String ANY_CITY = "Tutte le città";

    static final String PLACEHOLDER_IMAGE = "segnaposto.png";

    @FXML
    private ComboBox<Category> categoryBox;

    @FXML
    private ComboBox<City> cityBox;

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

    private Image placeholder;

    private Consumer<Item> itemSelected = item -> { };

    private boolean resetting;

    public ItemListController(SearchService search, CatalogService catalog) {
        this.search = search;
        this.catalog = catalog;
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        itemSelected = handler == null ? item -> { } : handler;
    }

    @FXML
    private void initialize() {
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
        List<Item> items;
        Map<Long, byte[]> covers;
        try {
            items = search.filter(categoryBox.getValue(), cityBox.getValue());
            covers = covers(items);
        } catch (DatabaseUnavailableException unreachable) {
            showUnavailable(unreachable);
            return;
        }
        cardPane.getChildren().setAll(items.stream().map(item -> card(item, covers.get(item.getId()))).toList());

        boolean empty = items.isEmpty();
        Forms.setShown(cardScroll, !empty);
        Forms.setShown(emptyLabel, empty);
        countLabel.setText(describeCount(items.size()));
    }

    @FXML
    private void onResetFilters() {
        resetting = true;
        try {
            categoryBox.setValue(null);
            cityBox.setValue(null);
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

    private Map<Long, byte[]> covers(List<Item> items) {
        return Map.of();
    }

    private ItemCard card(Item item, byte[] cover) {
        ItemCard card = new ItemCard(item, ItemCard.toImage(cover, placeholder));
        card.setOnItemSelected(this::onItemSelected);
        return card;
    }

    private void onItemSelected(Item item) {
        itemSelected.accept(item);
    }

    private Image loadPlaceholder() {
        URL url = ItemListController.class.getResource(PLACEHOLDER_IMAGE);
        return url == null ? null : new Image(url.toExternalForm());
    }

    private void setUpMenus() {
        categoryBox.setPromptText(ANY_CATEGORY);
        cityBox.setPromptText(ANY_CITY);
        categoryBox.setButtonCell(promptCell(ANY_CATEGORY));
        cityBox.setButtonCell(promptCell(ANY_CITY));

        categoryBox.valueProperty().addListener((property, before, now) -> onFilterChanged());
        cityBox.valueProperty().addListener((property, before, now) -> onFilterChanged());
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
                setText(empty || value == null ? prompt : value.toString());
            }
        };
    }

    static String describeCount(int count) {
        if (count == 0) {
            return "Nessun annuncio";
        }
        return count == 1 ? "1 annuncio" : count + " annunci";
    }
}
