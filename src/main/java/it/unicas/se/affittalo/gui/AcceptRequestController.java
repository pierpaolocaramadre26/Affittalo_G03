package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.BookingSummary;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * The «Accetta» window with the agreed price per day (task #202, user story
 * #154, criteria 1, 2 and 5).
 *
 * <p>The window only asks for the price: it does not accept anything itself.
 * «Conferma» closes it and gives the price to ReceivedRequestsController,
 * which calls {@link BookingService#accept(Booking, BigDecimal)} and shows
 * «Richiesta accettata» or the error as for every other answer (task #176).
 * The checks and the amounts of the summary come from
 * {@link BookingService#acceptSummary}, so the controller computes nothing.
 */
public class AcceptRequestController {

    static final String FXML_FILE = "accetta.fxml";

    static final String WINDOW_TITLE = "Accetta richiesta";

    @FXML
    private Label requestTitle;

    @FXML
    private Label requestPeriod;

    @FXML
    private TextField agreedPriceField;

    @FXML
    private Label priceError;

    @FXML
    private VBox summaryBox;

    @FXML
    private Label daysLabel;

    @FXML
    private Label pricePerDayLabel;

    @FXML
    private Label rentalLabel;

    @FXML
    private Label depositLabel;

    @FXML
    private Label totalLabel;

    @FXML
    private Label formError;

    @FXML
    private Button confirmButton;

    private final BookingService booking;
    private final Booking request;

    // Set by «Conferma»: empty while the window is open, and after «Annulla».
    private BigDecimal agreedPrice;

    public AcceptRequestController(BookingService booking, Booking request) {
        this.booking = booking;
        this.request = request;
    }

    @FXML
    private void initialize() {
        requestTitle.setText(request.getItem().getTitle() + " · "
                + PublicProfileController.fullName(request.getRenter()));
        requestPeriod.setText(AvailabilityController.describePeriod(request.getStartDate(), request.getEndDate()));
        // Criterion 2: the summary follows the field at every key.
        agreedPriceField.textProperty().addListener((property, before, now) -> refreshSummary());
        // Criterion 1: the price of the request, written as the owner would type it.
        agreedPriceField.setText(formatTyped(request.getPricePerDay()));
        refreshSummary();
    }

    @FXML
    private void onConfirm() {
        if (confirm()) {
            ((Stage) confirmButton.getScene().getWindow()).close();
        }
    }

    @FXML
    private void onCancel() {
        agreedPrice = null;
        ((Stage) confirmButton.getScene().getWindow()).close();
    }

    /**
     * Keeps the price typed if the service accepts it for the summary; false
     * (and the reason under the field) otherwise. Package-private so the tests
     * can call it without a window.
     */
    boolean confirm() {
        BookingSummary summary = refreshSummary();
        if (summary == null) {
            return false;
        }
        agreedPrice = summary.pricePerDay();
        return true;
    }

    /** The price chosen with «Conferma», or empty if the window was closed in another way. */
    public Optional<BigDecimal> agreedPrice() {
        return Optional.ofNullable(agreedPrice);
    }

    /**
     * Asks the service for the summary of the price in the field and shows it.
     * A price written badly is passed as null: the service answers with the
     * message of criterion 5, as it does for 0 (criterion 3) and for a price
     * above the request (criterion 4). «Conferma» works only with a summary.
     */
    private BookingSummary refreshSummary() {
        Forms.hideError(priceError);
        Forms.hideError(formError);
        Forms.clearInvalid(List.of(agreedPriceField));
        try {
            BookingSummary summary = booking.acceptSummary(request, parse(agreedPriceField.getText()));
            show(summary);
            confirmButton.setDisable(false);
            return summary;
        } catch (BookingException refused) {
            Forms.markInvalid(agreedPriceField);
            Forms.showError(priceError, refused.getMessage());
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
        }
        Forms.setShown(summaryBox, false);
        confirmButton.setDisable(true);
        return null;
    }

    private void show(BookingSummary summary) {
        daysLabel.setText(BookingRequestController.describeDays(summary.days()));
        pricePerDayLabel.setText(ItemCard.formatPricePerDay(summary.pricePerDay()));
        rentalLabel.setText(ItemCard.formatEuro(summary.rentalTotal()));
        depositLabel.setText(ItemCard.formatEuro(summary.deposit()));
        totalLabel.setText(ItemCard.formatEuro(summary.totalToPay()));
        Forms.setShown(summaryBox, true);
    }

    /** The amount as the search filters read it (ItemListController.parseAmount); null if it is not a number. */
    static BigDecimal parse(String text) {
        try {
            return ItemListController.parseAmount(text);
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** 20.00 → "20,00": the decimal comma, as the owner types it and as the message of criterion 5 says. */
    static String formatTyped(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
