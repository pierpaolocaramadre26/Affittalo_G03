package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.PublishRequest;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

public class PublishController {

    static final String NOT_A_NUMBER = "Inserisci un importo in euro, per esempio 12,50";

    @FXML private TextField titleField;
    @FXML private TextArea descriptionArea;
    @FXML private ComboBox<Category> categoryBox;
    @FXML private ComboBox<City> cityBox;
    @FXML private TextField priceField;
    @FXML private TextField depositField;

    @FXML private Label titleError;
    @FXML private Label descriptionError;
    @FXML private Label categoryError;
    @FXML private Label cityError;
    @FXML private Label priceError;
    @FXML private Label depositError;
    @FXML private Label formError;

    private final ListingService listings;
    private final CatalogService catalog;
    private final Runnable afterPublish;

    private final Map<Field, Control> fields = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    public PublishController(ListingService listings, CatalogService catalog, Runnable afterPublish) {
        this.listings = listings;
        this.catalog = catalog;
        this.afterPublish = afterPublish;
    }

    @FXML
    private void initialize() {
        fields.put(Field.TITLE, titleField);
        fields.put(Field.DESCRIPTION, descriptionArea);
        fields.put(Field.CATEGORY, categoryBox);
        fields.put(Field.CITY, cityBox);
        fields.put(Field.PRICE_PER_DAY, priceField);
        fields.put(Field.DEPOSIT, depositField);

        fieldErrors.put(Field.TITLE, titleError);
        fieldErrors.put(Field.DESCRIPTION, descriptionError);
        fieldErrors.put(Field.CATEGORY, categoryError);
        fieldErrors.put(Field.CITY, cityError);
        fieldErrors.put(Field.PRICE_PER_DAY, priceError);
        fieldErrors.put(Field.DEPOSIT, depositError);

        try {
            categoryBox.getItems().setAll(catalog.categories());
            cityBox.getItems().setAll(catalog.cities());
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    @FXML
    private void onPublish() {
        clearErrors();

        BigDecimal price;
        BigDecimal deposit;
        try {
            price = amount(priceField, Field.PRICE_PER_DAY);
            deposit = amount(depositField, Field.DEPOSIT);
        } catch (NumberFormatException notANumber) {
            return;
        }

        try {
            listings.publish(new PublishRequest(
                    titleField.getText(),
                    descriptionArea.getText(),
                    categoryBox.getValue(),
                    cityBox.getValue(),
                    price,
                    deposit,
                    // The «Aggiungi foto» button and the previews belong to the
                    // GUI task of story #128: until then the list is empty and
                    // the service answers «Aggiungi almeno una foto».
                    List.of()));
        } catch (InvalidListingDataException invalid) {
            showFieldError(invalid.getField(), invalid.getMessage());
            return;
        } catch (NotLoggedInException notLoggedIn) {
            Forms.showError(formError, notLoggedIn.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }

        Forms.inform(stage(), ListingService.PUBLISHED, "Il tuo annuncio è ora visibile nell'elenco.");
        afterPublish.run();
        stage().close();
    }

    @FXML
    private void onCancel() {
        stage().close();
    }

    private BigDecimal amount(TextField field, Field which) {
        String text = field.getText() == null ? "" : field.getText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text.replace(',', '.'));
        } catch (NumberFormatException notANumber) {
            showFieldError(which, NOT_A_NUMBER);
            throw notANumber;
        }
    }

    private void showFieldError(Field field, String message) {
        if (field == null || !fields.containsKey(field)) {
            Forms.showError(formError, message);
            return;
        }
        Forms.markInvalid(fields.get(field));
        Forms.showError(fieldErrors.get(field), message);
    }

    private void clearErrors() {
        Forms.clearInvalid(fields.values());
        fieldErrors.values().forEach(Forms::hideError);
        Forms.hideError(formError);
    }

    private Stage stage() {
        return (Stage) titleField.getScene().getWindow();
    }
}
