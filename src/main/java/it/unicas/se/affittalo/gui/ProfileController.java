package it.unicas.se.affittalo.gui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.ListingService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;

public class ProfileController {

    static final String FXML_FILE = "profilo.fxml";

    static final String MY_LISTINGS_TAB = "I miei annunci";
    static final String SENT_REQUESTS_TAB = "Richieste inviate";
    static final String NO_LISTINGS = "Non hai ancora pubblicato annunci";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private Label nameLabel;

    @FXML
    private Label emailLabel;

    @FXML
    private Label cityLabel;

    @FXML
    private Label memberSinceLabel;

    @FXML
    private TabPane profileTabs;

    @FXML
    private Tab myListingsTab;

    @FXML
    private Tab sentRequestsTab;

    @FXML
    private VBox sentRequestsBox;

    @FXML
    private TableView<Item> listingTable;

    @FXML
    private TableColumn<Item, String> titleColumn;

    @FXML
    private TableColumn<Item, String> priceColumn;

    @FXML
    private TableColumn<Item, String> publishedColumn;

    @FXML
    private Label formError;

    private final AuthService auth;
    private final ListingService listings;

    private Runnable back = () -> { };
    private Consumer<Item> itemSelected = item -> { };

    public ProfileController(AuthService auth, ListingService listings) {
        this.auth = auth;
        this.listings = listings;
    }

    public void setOnBack(Runnable handler) {
        back = handler == null ? () -> { } : handler;
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        itemSelected = handler == null ? item -> { } : handler;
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

        reload();
    }

    @FXML
    private void onBack() {
        back.run();
    }

    private void showUser(Optional<User> user) {
        nameLabel.setText(user.map(PublicProfileController::fullName).orElse(""));
        emailLabel.setText(user.map(User::getEmail).orElse(""));
        cityLabel.setText(user.map(User::getCity).map(Object::toString).orElse(""));
        LocalDateTime registeredAt = user.map(User::getRegisteredAt).orElse(null);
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

    static String formatDate(LocalDateTime when) {
        return when == null ? "" : DATE.format(when);
    }
}
