package it.unicas.se.affittalo.gui;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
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

    // Task #179: the texts of the form when it edits a listing instead of publishing one.
    static final String EDIT_TITLE = "Modifica annuncio";
    static final String SAVE_CHANGES = "Salva modifiche";
    static final String PHOTO_NOT_COPIED = "Impossibile leggere la foto";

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

    @FXML private Label pageTitle;
    @FXML private Button publishButton;

    private final ListingService listings;
    private final CatalogService catalog;
    private final Runnable afterPublish;

    /** Task #179: the listing to edit, or null when the form publishes a new one. */
    private final Item editedItem;

    private final Map<Field, Control> fields = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    private final List<Path> photos = new ArrayList<>();

    /** The form for a new listing («Pubblica»), as before task #179. */
    public PublishController(ListingService listings, CatalogService catalog, Runnable afterPublish) {
        this(listings, catalog, null, afterPublish);
    }

    /**
     * Task #179 (user story #158): the same form for an existing listing. With
     * an item the fields and the photos start from its data and the button is
     * «Salva modifiche» (criteria 1 and 4); with null it is the usual
     * publish form.
     *
     * @param item       the listing to edit, or null for a new one
     * @param afterSave  runs only after the data are saved in the database
     */
    public PublishController(ListingService listings, CatalogService catalog, Item item, Runnable afterSave) {
        this.listings = listings;
        this.catalog = catalog;
        this.editedItem = item;
        this.afterPublish = afterSave;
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

        if (editedItem != null) {
            fillFrom(editedItem);
        }
    }

    /**
     * Task #179, criterion 1: the form shows the current data of the listing.
     * The ComboBoxes find the right row because Category and City are equal
     * when their id is equal.
     */
    private void fillFrom(Item item) {
        pageTitle.setText(EDIT_TITLE);
        publishButton.setText(SAVE_CHANGES);
        titleField.setText(item.getTitle());
        descriptionArea.setText(item.getDescription());
        categoryBox.setValue(item.getCategory());
        cityBox.setValue(item.getCity());
        priceField.setText(asText(item.getPricePerDay()));
        depositField.setText(asText(item.getDeposit()));
        try {
            photos.addAll(savedPhotosAsFiles(item));
        } catch (IOException notCopied) {
            Forms.showError(photoError, PHOTO_NOT_COPIED);
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
        }
        showPreviews();
    }

    /**
     * The photos of the listing are in the database as bytes, but the form and
     * PublishRequest work with files (those chosen with «Aggiungi foto»). So
     * each saved photo is copied into a temporary file, in its order: the
     * user can remove it or keep it, and on «Salva modifiche» the service
     * reads it again like a new photo. The files are deleted when the app closes.
     */
    private List<Path> savedPhotosAsFiles(Item item) throws IOException {
        List<Path> files = new ArrayList<>();
        for (byte[] data : listings.photosOf(item)) {
            // The service checks the extension: a PNG starts with the byte 0x89, a JPEG does not.
            String extension = data.length > 0 && data[0] == (byte) 0x89 ? ".png" : ".jpg";
            Path file = Files.createTempFile("affittalo-foto-", extension);
            file.toFile().deleteOnExit();
            Files.write(file, data);
            files.add(file);
        }
        return files;
    }

    /** 12.50 → "12,50", as the user types it in the field. */
    static String asText(BigDecimal amount) {
        return amount == null ? "" : amount.toPlainString().replace('.', ',');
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

        PublishRequest request = new PublishRequest(
                titleField.getText(),
                descriptionArea.getText(),
                categoryBox.getValue(),
                cityBox.getValue(),
                price,
                deposit,
                List.copyOf(photos));

        try {
            if (editedItem == null) {
                listings.publish(request);
            } else {
                // Task #179: same checks and messages as publish (criterion 3).
                listings.update(editedItem, request);
            }
        } catch (InvalidListingDataException invalid) {
            showFieldError(invalid.getField(), invalid.getMessage());
            return;
        } catch (NotLoggedInException notLoggedIn) {
            Forms.showError(formError, notLoggedIn.getMessage());
            return;
        } catch (ListingException notTheOwner) {
            // Task #179, criterion 8: «Puoi modificare solo i tuoi annunci».
            Forms.showError(formError, notTheOwner.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }

        // Task #179: after an edit no window; «Modifiche salvate» is shown by
        // the profile, which runs afterSave (criterion 7).
        if (editedItem == null) {
            Forms.inform(stage(), ListingService.PUBLISHED, "Il tuo annuncio è ora visibile nell'elenco.");
        }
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
        for (Label fieldError : fieldErrors.values()) {
            Forms.hideError(fieldError);
        }
        Forms.hideError(formError);
    }

    private Stage stage() {
        return (Stage) titleField.getScene().getWindow();
    }
}
