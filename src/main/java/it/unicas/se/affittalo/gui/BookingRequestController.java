package it.unicas.se.affittalo.gui;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.BookingException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.AvailabilityService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.BookingSummary;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class BookingRequestController {

    static final String FXML_FILE = "richiesta.fxml";

    static final String REQUEST_BUTTON = "Richiedi";

    /** Shown inside the empty table when the owner has not entered any period (or only past ones). */
    static final String NO_PERIODS = "Il proprietario non ha indicato periodi di disponibilità futuri";

    @FXML
    private Label itemTitle;

    @FXML
    private Label itemPrice;

    /**
     * The periods in which the owner made the item available: the same table
     * (Dal, Al, Giorni) as the «Disponibilità» screen of the owner.
     */
    @FXML
    private TableView<Availability> periodTable;

    @FXML
    private TableColumn<Availability, String> startColumn;

    @FXML
    private TableColumn<Availability, String> endColumn;

    @FXML
    private TableColumn<Availability, String> daysColumn;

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
    private final AvailabilityService availability;
    private final Item item;
    private final Clock clock;

    private final Map<Field, DatePicker> pickers = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    /**
     * @param booking      the rules of the request (summary and saving)
     * @param availability where the periods entered by the owner are read; the GUI
     *                     never uses the repositories directly (user story #84)
     * @param item         the listing the user wants to rent
     */
    public BookingRequestController(BookingService booking, AvailabilityService availability, Item item) {
        this(booking, availability, item, Clock.systemDefaultZone());
    }

    /** For the tests: a fixed "today", so that past periods are always the same. */
    BookingRequestController(BookingService booking, AvailabilityService availability, Item item, Clock clock) {
        this.booking = booking;
        this.availability = availability;
        this.item = item;
        this.clock = clock;
    }

    @FXML
    private void initialize() {
        pickers.put(Field.START_DATE, startPicker);
        pickers.put(Field.END_DATE, endPicker);
        fieldErrors.put(Field.START_DATE, startError);
        fieldErrors.put(Field.END_DATE, endError);

        itemTitle.setText(item.getTitle());
        itemPrice.setText(ItemCard.formatPricePerDay(item.getPricePerDay()));
        showPeriods();

        // The dates can be typed (gg/mm/aaaa) as well as picked from the calendar.
        Forms.allowTypedDates(startPicker, endPicker);
        startPicker.valueProperty().addListener((property, before, now) -> updateSummary());
        endPicker.valueProperty().addListener((property, before, now) -> updateSummary());

        Forms.setShown(summaryBox, false);
        sendButton.setDisable(true);
    }

    @FXML
    private void onSend() {
        send();
        // «Richiesta inviata» or an error appeared: the window adapts its height.
        Forms.fitWindow(sendButton);
    }

    private void send() {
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

    /**
     * Writes under the price the periods entered by the owner, so that the
     * user chooses dates that the service will accept («L'oggetto non è
     * disponibile in queste date» otherwise). If the database cannot be read
     * the message appears in the red box and the dialog stays usable: the
     * service checks the dates again anyway when they are chosen.
     */
    private void showPeriods() {
        // Same columns and same date format as AvailabilityController, reusing its
        // helpers: the owner and the renter read the periods in the same way.
        startColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.formatDate(row.getValue().getStartDate())));
        endColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.formatDate(row.getValue().getEndDate())));
        daysColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.describeDays(row.getValue().getStartDate(), row.getValue().getEndDate())));
        periodTable.setPlaceholder(new Label(NO_PERIODS));
        // Columns as wide as their text, horizontal scroll bar if they do not fit.
        Forms.fitColumnsToContent(periodTable);
        try {
            periodTable.getItems().setAll(bookablePeriods(availability.periodsOf(item), LocalDate.now(clock)));
        } catch (DatabaseUnavailableException unreachable) {
            periodTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /**
     * Called whenever a date changes. The summary or an error message appears
     * or disappears, so afterwards the window takes again the size of its
     * content, as the other screens do, without the user widening it by hand.
     */
    private void updateSummary() {
        refreshSummary();
        Forms.fitWindow(sendButton);
    }

    private void refreshSummary() {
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
        for (Label fieldError : fieldErrors.values()) {
            Forms.hideError(fieldError);
        }
        Forms.hideError(formError);
    }

    /**
     * The rows of the table, in date order (the service already sorts them).
     * A period that ended before today is left out, because it cannot be
     * booked any more (the rental cannot start in the past); a period in
     * progress is kept. An empty list makes the table show {@link #NO_PERIODS}.
     */
    static List<Availability> bookablePeriods(List<Availability> periods, LocalDate today) {
        List<Availability> bookable = new ArrayList<>();
        for (Availability period : periods) {
            // A period already over cannot be booked; one in progress can.
            if (!period.getEndDate().isBefore(today)) {
                bookable.add(period);
            }
        }
        return bookable;
    }

    static String describeDays(long days) {
        if (days == 1) {
            return "1 giorno";
        }
        return days + " giorni";
    }
}
