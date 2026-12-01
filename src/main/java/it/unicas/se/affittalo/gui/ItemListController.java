package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;

/**
 * The list of listings with the filters «Categoria» and «Città»
 * (task #71, user story #8).
 *
 * <h2>What the screen does, criterion by criterion</h2>
 * <ul>
 *   <li>criterion 1: on opening it asks for every active listing,
 *       {@code search.filter(null, null)};</li>
 *   <li>criterion 2: one row per listing, with title, price per day, deposit
 *       and city;</li>
 *   <li>criteria 3, 4 and 5: whenever one of the two menus changes, it asks
 *       the service again with both selected values (an empty menu is
 *       {@code null}, i.e. "any");</li>
 *   <li>criterion 6: «Azzera filtri» empties both menus and shows the full
 *       list again;</li>
 *   <li>criterion 7: when nothing matches, «Nessun annuncio trovato» appears
 *       in place of the table.</li>
 * </ul>
 *
 * <h2>Who does the filtering</h2>
 * <p>Not this class: the database does it (task #72), through
 * {@link SearchService}. The controller only passes the two selected values
 * and shows what comes back. As required by user story #84 (criterion 7) it
 * talks to the services only, never to the repositories: {@code ArchitectureTest}
 * checks it at every build.
 *
 * <h2>How it is built</h2>
 * <p>Like the other controllers: {@link Navigator} creates it with
 * {@code new}, passing the services, and the FXMLLoader only fills the
 * {@code @FXML} fields. It is a piece of the main window: {@link MainController}
 * puts its view in the centre, under the top bar.
 */
public class ItemListController {

    /** The FXML file of this screen, in the same folder as the others. */
    static final String FXML_FILE = "elenco.fxml";

    /** The exact text of user story #8, criterion 7. */
    static final String NO_RESULTS = "Nessun annuncio trovato";

    /** Prompt of the menus when nothing is selected, i.e. when the filter is off. */
    static final String ANY_CATEGORY = "Tutte le categorie";
    static final String ANY_CITY = "Tutte le città";

    /** Euro amounts written the Italian way: "12,50 €". */
    private static final NumberFormat EURO = NumberFormat.getCurrencyInstance(Locale.ITALY);

    @FXML
    private ComboBox<Category> categoryBox;

    @FXML
    private ComboBox<City> cityBox;

    @FXML
    private Label countLabel;

    @FXML
    private TableView<Item> itemTable;

    @FXML
    private TableColumn<Item, String> titleColumn;

    @FXML
    private TableColumn<Item, BigDecimal> priceColumn;

    @FXML
    private TableColumn<Item, BigDecimal> depositColumn;

    @FXML
    private TableColumn<Item, City> cityColumn;

    @FXML
    private Label emptyLabel;

    @FXML
    private HBox errorBox;

    @FXML
    private Label errorLabel;

    private final SearchService search;
    private final CatalogService catalog;

    /**
     * True while «Azzera filtri» empties the two menus. Each menu that changes
     * would start a new query: the flag silences them, so the full list is
     * read once, not twice.
     */
    private boolean resetting;

    public ItemListController(SearchService search, CatalogService catalog) {
        this.search = search;
        this.catalog = catalog;
    }

    /** Called by the FXMLLoader once the {@code @FXML} fields are filled. */
    @FXML
    private void initialize() {
        emptyLabel.setText(NO_RESULTS);
        setUpColumns();
        setUpMenus();
        loadMenus();
        refresh(); // criterion 1: no filter selected, every active listing
    }

    /**
     * Reads the listings again with the filters currently selected. Public
     * because the main window calls it after a new listing is published.
     */
    public void refresh() {
        Forms.setShown(errorBox, false);
        List<Item> items;
        try {
            items = search.filter(categoryBox.getValue(), cityBox.getValue());
        } catch (DatabaseUnavailableException unreachable) {
            showUnavailable(unreachable);
            return;
        }
        itemTable.getItems().setAll(items);

        // Criterion 7: an empty result shows the message instead of the table.
        boolean empty = items.isEmpty();
        Forms.setShown(itemTable, !empty);
        Forms.setShown(emptyLabel, empty);
        countLabel.setText(describeCount(items.size()));
    }

    // ------------------------------------------------------------------ actions

    /** «Azzera filtri» (criterion 6): both menus back to "any", full list. */
    @FXML
    private void onResetFilters() {
        // Empty both menus without a query for each change...
        resetting = true;
        try {
            categoryBox.setValue(null);
            cityBox.setValue(null);
        } finally {
            resetting = false;
        }
        // ...then read the full list once.
        refresh();
    }

    /**
     * «Riprova» in the error box: the database was down, maybe now it is back.
     * The menus are read again too, in case they were empty because of the failure.
     */
    @FXML
    private void onRetry() {
        if (categoryBox.getItems().isEmpty() || cityBox.getItems().isEmpty()) {
            loadMenus();
        }
        refresh();
    }

    // ------------------------------------------------------------------ set-up

    /**
     * Tells each column which value of the {@link Item} it shows (criterion 2).
     *
     * <p>A lambda instead of {@code PropertyValueFactory("title")}: the name of
     * the getter is checked by the compiler, not looked up by reflection at run
     * time, so a typo is a compile error and not an empty column.
     */
    private void setUpColumns() {
        titleColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().getTitle()));
        priceColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().getPricePerDay()));
        depositColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().getDeposit()));
        cityColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue().getCity()));

        // The value stays a BigDecimal, so clicking the header sorts by amount
        // (2 € before 10 €); only the text in the cell is formatted.
        priceColumn.setCellFactory(column -> textCell(amount -> formatEuro(amount) + " / giorno"));
        depositColumn.setCellFactory(column -> textCell(ItemListController::formatEuro));
        // City.toString() already gives "Cassino (FR)", as in the menu.
        cityColumn.setCellFactory(column -> textCell(City::toString));
    }

    /**
     * Each menu shows "any" when empty and starts a new query when it changes
     * (criteria 3, 4 and 5).
     */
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

    /** Fills the two menus from the catalogue (the same lists as the registration form). */
    private void loadMenus() {
        try {
            categoryBox.getItems().setAll(catalog.categories());
            cityBox.getItems().setAll(catalog.cities());
        } catch (DatabaseUnavailableException unreachable) {
            showUnavailable(unreachable);
        }
    }

    /**
     * The database does not answer: same message as the rest of the app
     * («Servizio non disponibile, riprova più tardi», user story #75 criterion 6)
     * with a «Riprova» button, so the window stays usable.
     *
     * <p>The table is emptied and hidden: the rows on screen were read with
     * the previous filters, and leaving them under a menu that now says
     * something else would show listings that do not match it.
     */
    private void showUnavailable(DatabaseUnavailableException unreachable) {
        itemTable.getItems().clear();
        Forms.setShown(itemTable, false);
        Forms.setShown(emptyLabel, false);
        countLabel.setText("");
        errorLabel.setText(unreachable.getMessage());
        Forms.setShown(errorBox, true);
    }

    // ------------------------------------------------------------------ cells and text

    /**
     * A table cell that shows its value through {@code format}, and nothing
     * when the row is empty (JavaFX reuses cells, so an empty one must be
     * cleaned or it would keep the text of the row it showed before).
     */
    private static <T> TableCell<Item, T> textCell(Function<T, String> format) {
        return new TableCell<>() {
            @Override
            protected void updateItem(T value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : format.apply(value));
            }
        };
    }

    /**
     * The cell drawn on the closed menu. With nothing selected it shows the
     * prompt ("Tutte le categorie"). The custom cell is needed because the
     * standard one, after a value is chosen and then cleared by «Azzera
     * filtri», stays blank instead of showing the prompt again.
     */
    private static <T> ListCell<T> promptCell(String prompt) {
        return new ListCell<>() {
            @Override
            protected void updateItem(T value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? prompt : value.toString());
            }
        };
    }

    /** "12,50 €": the Italian currency format. Package-private for the tests. */
    static String formatEuro(BigDecimal amount) {
        return EURO.format(amount);
    }

    /** "1 annuncio", "12 annunci", "Nessun annuncio": the counter above the table. */
    static String describeCount(int count) {
        if (count == 0) {
            return "Nessun annuncio";
        }
        return count == 1 ? "1 annuncio" : count + " annunci";
    }
}
