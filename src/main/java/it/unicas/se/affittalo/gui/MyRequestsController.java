package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.service.BookingService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * The section «Le mie richieste» (task #125, user story #14, criterion 10).
 *
 * <p>Like the details of a listing (task #103), it is not a window of its own:
 * MainController shows it in the centre of the main window instead of the
 * list, and «Torna all'elenco» runs the handler given with {@link #setOnBack}.
 *
 * <p>The rows come from {@link BookingService#myBookings()}: only the requests
 * of the user logged in, the most recent first. The order is the one of the
 * service, so the columns cannot be sorted by a click.
 */
public class MyRequestsController {

    static final String FXML_FILE = "richieste.fxml";

    static final String MY_REQUESTS_BUTTON = "Le mie richieste";
    static final String NO_REQUESTS = "Non hai ancora inviato richieste";

    @FXML
    private TableView<Booking> requestTable;

    @FXML
    private TableColumn<Booking, String> itemColumn;

    @FXML
    private TableColumn<Booking, String> datesColumn;

    @FXML
    private TableColumn<Booking, String> totalColumn;

    @FXML
    private TableColumn<Booking, String> statusColumn;

    @FXML
    private Label formError;

    private final BookingService booking;

    private Runnable back = () -> { };

    public MyRequestsController(BookingService booking) {
        this.booking = booking;
    }

    @FXML
    private void initialize() {
        itemColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(row.getValue().getItem().getTitle()));
        datesColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.describePeriod(row.getValue().getStartDate(), row.getValue().getEndDate())));
        totalColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(ItemCard.formatEuro(totalToPay(row.getValue()))));
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(describeStatus(row.getValue().getStatus())));
        requestTable.setPlaceholder(new Label(NO_REQUESTS));

        reload();
    }

    public void setOnBack(Runnable handler) {
        back = handler == null ? () -> { } : handler;
    }

    @FXML
    private void onBack() {
        back.run();
    }

    private void reload() {
        Forms.hideError(formError);
        try {
            requestTable.getItems().setAll(booking.myBookings());
        } catch (DatabaseUnavailableException unreachable) {
            requestTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /**
     * Rental total plus deposit, the same «Totale da pagare» the renter saw in
     * the summary before sending the request (task #124). Both amounts are the
     * copies kept in the booking, so a later change of the item's price does
     * not change them.
     */
    static BigDecimal totalToPay(Booking request) {
        return request.getTotal().add(request.getDeposit());
    }

    /** The Italian label of the status, e.g. «In attesa», never the constant name. */
    static String describeStatus(BookingStatus status) {
        return status == null ? "" : status.getLabel();
    }
}
