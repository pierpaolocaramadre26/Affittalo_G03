package it.unicas.se.affittalo.gui;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.PublishRequest;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

public class PublishController {

    static final String NOT_A_NUMBER = "Inserisci un importo in euro, per esempio 12,50";

    static final String ADD_PHOTOS = "Aggiungi foto";
    static final String REMOVE_PHOTO = "Rimuovi";
    static final String COVER = "Copertina";
    static final String IMAGE_FILES = "Immagini JPG o PNG";
    static final List<String> EXTENSIONS = List.of("*.jpg", "*.jpeg", "*.png");

    static final double PREVIEW_WIDTH = 90;
    static final double PREVIEW_HEIGHT = 70;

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

    @FXML private Button addPhotoButton;
    @FXML private HBox photoBox;
    @FXML private Label photoError;

    private final ListingService listings;
    private final CatalogService catalog;
    private final Runnable afterPublish;

    private final Map<Field, Control> fields = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    private final List<Path> photos = new ArrayList<>();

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
        fieldErrors.put(Field.PHOTOS, photoError);

        showPreviews();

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
                    List.copyOf(photos)));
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
    private void onAddPhotos() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(ADD_PHOTOS);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(IMAGE_FILES, EXTENSIONS));
        List<File> chosen = chooser.showOpenMultipleDialog(stage());
        if (chosen == null || chosen.isEmpty()) {
            return;
        }
        // The FileChooser gives File objects, the service works with Path objects.
        List<Path> paths = new ArrayList<>();
        for (File file : chosen) {
            paths.add(file.toPath());
        }
        addChosen(paths);
    }

    void addChosen(List<Path> chosen) {
        Forms.hideError(photoError);
        int room = Math.max(ItemPhoto.MAX_PHOTOS_PER_ITEM - photos.size(), 0);
        photos.addAll(chosen.subList(0, Math.min(room, chosen.size())));
        if (chosen.size() > room) {
            Forms.showError(photoError, ListingService.TOO_MANY_PHOTOS);
        }
        showPreviews();
    }

    List<Path> chosenPhotos() {
        return List.copyOf(photos);
    }

    private void removePhoto(int index) {
        photos.remove(index);
        Forms.hideError(photoError);
        showPreviews();
    }

    private void showPreviews() {
        photoBox.getChildren().clear();
        for (int index = 0; index < photos.size(); index++) {
            photoBox.getChildren().add(preview(photos.get(index), index));
        }
        addPhotoButton.setDisable(photos.size() >= ItemPhoto.MAX_PHOTOS_PER_ITEM);
    }

    private VBox preview(Path photo, int index) {
        ImageView image = new ImageView(new Image(photo.toUri().toString(), PREVIEW_WIDTH, PREVIEW_HEIGHT, true, true, false));
        image.setFitWidth(PREVIEW_WIDTH);
        image.setFitHeight(PREVIEW_HEIGHT);
        image.setPreserveRatio(true);

        // Only the first photo is the cover and gets the caption.
        Label caption = new Label();
        if (index == 0) {
            caption.setText(COVER);
        }
        caption.getStyleClass().add("etichetta-copertina");

        Button remove = new Button(REMOVE_PHOTO);
        remove.getStyleClass().add("secondario");
        remove.setOnAction(event -> removePhoto(index));

        VBox box = new VBox(4, image, caption, remove);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("anteprima-foto");
        return box;
    }

    @FXML
    private void onCancel() {
        stage().close();
    }

    private BigDecimal amount(TextField field, Field which) {
        String text = "";
        if (field.getText() != null) {
            text = field.getText().trim();
        }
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
        if (field == null || !fieldErrors.containsKey(field)) {
            Forms.showError(formError, message);
            return;
        }
        if (!fields.containsKey(field)) {
            Forms.showError(fieldErrors.get(field), message);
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
