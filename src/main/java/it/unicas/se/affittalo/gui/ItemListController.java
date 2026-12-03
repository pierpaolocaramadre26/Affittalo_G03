package it.unicas.se.affittalo.gui;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.net.URL;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

public class ItemListController {

    static final String FXML_FILE = "elenco.fxml";

    static final String NO_RESULTS = "Nessun annuncio trovato";

    static final String ANY_CATEGORY = "Tutte le categorie";
    static final String ANY_CITY = "Tutte le città";

    static final String PLACEHOLDER_IMAGE = "segnaposto.png";

    static final double CARD_WIDTH = 220;
    static final double COVER_HEIGHT = 150;

    private static final NumberFormat EURO = NumberFormat.getCurrencyInstance(Locale.ITALY);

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

    private boolean resetting;

    public ItemListController(SearchService search, CatalogService catalog) {
        this.search = search;
        this.catalog = catalog;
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

    private VBox card(Item item, byte[] cover) {
        Label title = new Label(item.getTitle());
        title.getStyleClass().add("titolo-scheda");
        title.setWrapText(true);
        title.setMaxWidth(CARD_WIDTH - 24);

        Label price = new Label(formatPricePerDay(item.getPricePerDay()));
        price.getStyleClass().add("prezzo-scheda");

        Label city = new Label(item.getCity().toString());
        city.getStyleClass().add("citta-scheda");

        VBox text = new VBox(4, title, price, city);
        text.getStyleClass().add("testo-scheda");

        VBox card = new VBox(coverView(cover), text);
        card.getStyleClass().add("scheda-annuncio");
        card.setPrefWidth(CARD_WIDTH);
        card.setMinWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        return card;
    }

    private ImageView coverView(byte[] cover) {
        Image image = cover == null ? placeholder : new Image(new ByteArrayInputStream(cover));
        if (image == null || image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
            image = placeholder;
        }
        ImageView view = new ImageView(image);
        if (image != null) {
            view.setViewport(fillViewport(image.getWidth(), image.getHeight(), CARD_WIDTH, COVER_HEIGHT));
        }
        view.setFitWidth(CARD_WIDTH);
        view.setFitHeight(COVER_HEIGHT);
        view.setSmooth(true);
        Rectangle clip = new Rectangle(CARD_WIDTH, COVER_HEIGHT);
        clip.setArcWidth(24);
        clip.setArcHeight(24);
        view.setClip(clip);
        return view;
    }

    static Rectangle2D fillViewport(double imageWidth, double imageHeight, double boxWidth, double boxHeight) {
        double scale = Math.max(boxWidth / imageWidth, boxHeight / imageHeight);
        double width = boxWidth / scale;
        double height = boxHeight / scale;
        return new Rectangle2D((imageWidth - width) / 2, (imageHeight - height) / 2, width, height);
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

    static String formatEuro(BigDecimal amount) {
        return EURO.format(amount);
    }

    static String formatPricePerDay(BigDecimal amount) {
        return formatEuro(amount) + " al giorno";
    }

    static String describeCount(int count) {
        if (count == 0) {
            return "Nessun annuncio";
        }
        return count == 1 ? "1 annuncio" : count + " annunci";
    }
}
