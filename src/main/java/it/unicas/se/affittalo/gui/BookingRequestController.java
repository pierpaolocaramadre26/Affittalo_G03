package it.unicas.se.affittalo.gui;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.BookingException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.BookingSummary;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class BookingRequestController {

    static final String FXML_FILE = "richiesta.fxml";

    static final String REQUEST_BUTTON = "Richiedi";
    static final String LOGIN_HINT = "Accedi per richiedere un noleggio";

    @FXML
    private Label itemTitle;

    @FXML
    private Label itemPrice;

    @FXML
    private DatePicker startPicker;

    @FXML
    private DatePicker endPicker;

    @FXML
    private Label startError;

    @FXML
    private Label endError;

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
    private Label doneLabel;

    @FXML
    private Button sendButton;

    private final BookingService booking;
    private final Item item;

    private final Map<Field, DatePicker> pickers = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    public BookingRequestController(BookingService booking, Item item) {
        this.booking = booking;
        this.item = item;
    }

    @FXML
    private void initialize() {
        pickers.put(Field.START_DATE, startPicker);
        pickers.put(Field.END_DATE, endPicker);
        fieldErrors.put(Field.START_DATE, startError);
        fieldErrors.put(Field.END_DATE, endError);

        itemTitle.setText(item.getTitle());
        itemPrice.setText(ItemCard.formatPricePerDay(item.getPricePerDay()));

        startPicker.valueProperty().addListener((property, before, now) -> updateSummary());
        endPicker.valueProperty().addListener((property, before, now) -> updateSummary());

        Forms.setShown(summaryBox, false);
        sendButton.setDisable(true);
    }

    @FXML
    private void onSend() {
        clearMessages();
        try {
            booking.request(item, startPicker.getValue(), endPicker.getValue());
        } catch (BookingException refused) {
            showError(refused.getField(), refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        startPicker.setDisable(true);
        endPicker.setDisable(true);
        sendButton.setDisable(true);
        Forms.showError(doneLabel, BookingService.REQUEST_SENT);
    }

    @FXML
    private void onClose() {
        ((Stage) sendButton.getScene().getWindow()).close();
    }

    private void updateSummary() {
        clearMessages();
        Forms.setShown(summaryBox, false);
        sendButton.setDisable(true);

        LocalDate start = startPicker.getValue();
        LocalDate end = endPicker.getValue();
        if (start == null || end == null) {
            return;
        }
        try {
            show(booking.summary(item, start, end));
        } catch (BookingException refused) {
            showError(refused.getField(), refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        sendButton.setDisable(false);
    }

    private void show(BookingSummary summary) {
        daysLabel.setText(describeDays(summary.days()));
        pricePerDayLabel.setText(ItemCard.formatPricePerDay(summary.pricePerDay()));
        rentalLabel.setText(ItemCard.formatEuro(summary.rentalTotal()));
        depositLabel.setText(ItemCard.formatEuro(summary.deposit()));
        totalLabel.setText(ItemCard.formatEuro(summary.totalToPay()));
        Forms.setShown(summaryBox, true);
    }

    private void showError(Field field, String message) {
        if (field == null) {
            Forms.showError(formError, message);
            return;
        }
        Forms.markInvalid(pickers.get(field));
        Forms.showError(fieldErrors.get(field), message);
    }

    private void clearMessages() {
        Forms.clearInvalid(pickers.values());
        fieldErrors.values().forEach(Forms::hideError);
        Forms.hideError(formError);
    }

    static String describeDays(long days) {
        return days == 1 ? "1 giorno" : days + " giorni";
    }
}
