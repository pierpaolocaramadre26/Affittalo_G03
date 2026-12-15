package it.unicas.se.affittalo.gui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;

import it.unicas.se.affittalo.error.AvailabilityException;
import it.unicas.se.affittalo.error.AvailabilityException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.AvailabilityService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

public class AvailabilityController {

    static final String FXML_FILE = "disponibilita.fxml";

    static final String NO_PERIODS = "Nessun periodo inserito";
    static final String CONFIRM_DELETE = "Eliminare questo periodo di disponibilità?";
    static final String AVAILABLE_DAY = "giorno-disponibile";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private Label itemTitle;

    @FXML
    private TableView<Availability> periodTable;

    @FXML
    private TableColumn<Availability, String> startColumn;

    @FXML
    private TableColumn<Availability, String> endColumn;

    @FXML
    private TableColumn<Availability, String> daysColumn;

    @FXML
    private Button deleteButton;

    @FXML
    private DatePicker startPicker;

    @FXML
    private DatePicker endPicker;

    @FXML
    private Label startError;

    @FXML
    private Label endError;

    @FXML
    private Label formError;

    @FXML
    private Label doneLabel;

    private final AvailabilityService availability;
    private final Item item;

    private final Map<Field, DatePicker> pickers = new EnumMap<>(Field.class);
    private final Map<Field, Label> fieldErrors = new EnumMap<>(Field.class);

    public AvailabilityController(AvailabilityService availability, Item item) {
        this.availability = availability;
        this.item = item;
    }

    @FXML
    private void initialize() {
        pickers.put(Field.START_DATE, startPicker);
        pickers.put(Field.END_DATE, endPicker);
        fieldErrors.put(Field.START_DATE, startError);
        fieldErrors.put(Field.END_DATE, endError);

        itemTitle.setText(item.getTitle());
        startColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(formatDate(row.getValue().getStartDate())));
        endColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(formatDate(row.getValue().getEndDate())));
        daysColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                describeDays(row.getValue().getStartDate(), row.getValue().getEndDate())));
        periodTable.setPlaceholder(new Label(NO_PERIODS));
        // Columns as wide as their text, horizontal scroll bar if they do not fit.
        Forms.fitColumnsToContent(periodTable);
        deleteButton.disableProperty().bind(periodTable.getSelectionModel().selectedItemProperty().isNull());

        // The dates can be typed (gg/mm/aaaa) as well as picked from the calendar.
        Forms.allowTypedDates(startPicker, endPicker);
        startPicker.setDayCellFactory(picker -> new AvailableDayCell());
        endPicker.setDayCellFactory(picker -> new AvailableDayCell());

        reload();
    }

    @FXML
    private void onAdd() {
        clearMessages();
        try {
            availability.add(item, startPicker.getValue(), endPicker.getValue());
        } catch (AvailabilityException invalid) {
            showFieldError(invalid.getField(), invalid.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        startPicker.setValue(null);
        endPicker.setValue(null);
        reload();
        Forms.showError(doneLabel, AvailabilityService.ADDED);
    }

    @FXML
    private void onDelete() {
        Availability selected = periodTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        clearMessages();
        String period = describePeriod(selected.getStartDate(), selected.getEndDate());
        if (!Forms.confirm(stage(), CONFIRM_DELETE, period)) {
            return;
        }
        try {
            availability.remove(selected);
        } catch (AvailabilityException refused) {
            Forms.showError(formError, refused.getMessage());
            return;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return;
        }
        reload();
        Forms.showError(doneLabel, AvailabilityService.REMOVED);
    }

    @FXML
    private void onClose() {
        stage().close();
    }

    private void reload() {
        try {
            periodTable.getItems().setAll(availability.periodsOf(item));
        } catch (DatabaseUnavailableException unreachable) {
            periodTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    private boolean isInAPeriod(LocalDate day) {
        for (Availability period : periodTable.getItems()) {
            if (!day.isBefore(period.getStartDate()) && !day.isAfter(period.getEndDate())) {
                return true;
            }
        }
        return false;
    }

    private void showFieldError(Field field, String message) {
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
        Forms.hideError(doneLabel);
    }

    private Stage stage() {
        return (Stage) periodTable.getScene().getWindow();
    }

    static String formatDate(LocalDate date) {
        if (date == null) {
            return "";
        }
        return DATE.format(date);
    }

    static String describePeriod(LocalDate start, LocalDate end) {
        return "Dal " + formatDate(start) + " al " + formatDate(end);
    }

    static String describeDays(LocalDate start, LocalDate end) {
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days == 1) {
            return "1 giorno";
        }
        return days + " giorni";
    }

    private final class AvailableDayCell extends DateCell {

        @Override
        public void updateItem(LocalDate day, boolean empty) {
            super.updateItem(day, empty);
            getStyleClass().remove(AVAILABLE_DAY);
            if (!empty && day != null && isInAPeriod(day)) {
                getStyleClass().add(AVAILABLE_DAY);
            }
        }
    }
}
