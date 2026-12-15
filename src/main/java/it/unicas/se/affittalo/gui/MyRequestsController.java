package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.util.Optional;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.service.BookingService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * The requests sent by the user (task #125, user story #14, criterion 10).
 *
 * <p>Since task #171 (user story #156, criteria 7 and 8) it is not a section of
 * the main window any more but the content of the tab «Richieste inviate» of
 * «Il mio profilo»: Navigator loads richieste.fxml with this controller and
 * gives the view to ProfileController. The tab has no «Torna all'elenco» of
 * its own, the one of the profile is enough.
 *
 * <p>The rows come from {@link BookingService#myBookings()}: only the requests
 * of the user logged in, the most recent first. The order is the one of the
 * service, so the columns cannot be sorted by a click.
 *
 * <p>Task #195 (user story #164, simulated payment) adds the column
 * «Pagamento» and the button «Paga» under the table. The button works on the
 * selected row and is enabled only when {@link BookingService#canPay} says so:
 * a «Confermata» booking of the user, not paid yet (criterion 1). It opens a
 * summary with «Conferma pagamento» and «Annulla» (criterion 2); no card or
 * account data is asked, because the payment is simulated (criterion 3).
 *
 * <p>The amount is not handed to the owner at once: the platform holds it
 * until the rental is concluded. The summary says so before the payment
 * (criterion 2) and the column «Pagamento» says it after, with a different
 * sentence for the renter (criterion 5) and for the owner (criterion 6).
 */
public class MyRequestsController {

    static final String FXML_FILE = "richieste.fxml";

    static final String NO_REQUESTS = "Non hai ancora inviato richieste";

    // Texts of the payment (task #195). They are constants so that the tests
    // compare the very same strings the user reads: one copy, not two.
    static final String PAY_BUTTON = "Paga";
    static final String PAID_ON = "Pagato il ";
    static final String PAYMENT_SAVED = "Pagamento registrato";
    static final String HELD = "L'importo resta trattenuto dalla piattaforma fino alla conclusione del noleggio";

    // What follows «Pagato il gg/mm/aaaa» in the column «Pagamento»: the same
    // fact, the money is held, told from the side of who reads the row.
    static final String HELD_FOR_RENTER = " · trattenuto fino alla conclusione";
    static final String HELD_FOR_OWNER = " · ti sarà versato alla conclusione del noleggio";

    // The two buttons of the summary window. ButtonData tells JavaFX which is
    // the "yes" and which the "no", so they are placed as the operating system
    // expects and the Esc key means «Annulla».
    static final ButtonType CONFIRM_PAYMENT = new ButtonType("Conferma pagamento", ButtonBar.ButtonData.OK_DONE);
    static final ButtonType CANCEL_PAYMENT = new ButtonType("Annulla", ButtonBar.ButtonData.CANCEL_CLOSE);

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
    private TableColumn<Booking, String> paymentColumn;

    @FXML
    private Button payButton;

    @FXML
    private Label formError;

    private final BookingService booking;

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
        paymentColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(describePayment(row.getValue())));
        requestTable.setPlaceholder(new Label(NO_REQUESTS));
        // Columns as wide as their text, horizontal scroll bar if they do not fit.
        Forms.fitColumnsToContent(requestTable);

        // «Paga» follows the selected row: every time the selection changes
        // the service decides again. With no row selected (also right after a
        // reload, which replaces all the rows) the button is disabled.
        payButton.setDisable(true);
        requestTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, before, selected) -> payButton.setDisable(!booking.canPay(selected)));

        reload();
    }

    /**
     * «Paga»: shows the summary and, only if the user answers «Conferma
     * pagamento», asks the service to save the payment. «Pagamento registrato»
     * appears after {@link #pay} returns, i.e. after the database has saved
     * the date (criterion 4); with «Annulla» or Esc nothing changes.
     */
    @FXML
    private void onPay() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Alert summary = paymentDialog(selected);
        summary.initOwner(requestTable.getScene().getWindow());
        // The button pressed, or nothing if the window is closed with Esc or the X:
        // only «Conferma pagamento» counts as a confirmation.
        Optional<ButtonType> pressed = summary.showAndWait();
        boolean confirmed = false;
        if (pressed.isPresent() && pressed.get() == CONFIRM_PAYMENT) {
            confirmed = true;
        }
        if (confirmed && pay(selected)) {
            Forms.inform(requestTable.getScene().getWindow(), PAYMENT_SAVED,
                    "Totale pagato: " + ItemCard.formatEuro(totalToPay(selected)));
        }
    }

    /**
     * Pays the booking and reloads the table, so the row shows «Pagato il
     * gg/mm/aaaa» and «Paga» is disabled again (criterion 5). Kept apart from
     * {@link #onPay} so that the tests can call it without opening windows.
     *
     * @return true if the payment was saved; false if the service refused it,
     *         and the reason is in the red label under the table
     */
    boolean pay(Booking selected) {
        try {
            booking.pay(selected);
            reload();
            return true;
        } catch (BookingException notTheRenter) {
            // «Puoi pagare solo i tuoi noleggi» (criterion 7, task #193).
            Forms.showError(formError, notTheRenter.getMessage());
        } catch (DatabaseUnavailableException unreachable) {
            // The service rolled back: the booking is still to be paid.
            Forms.showError(formError, unreachable.getMessage());
        } catch (IllegalStateException notPayable) {
            // The row was out of date (e.g. already paid): the reload shows
            // the state saved in the database.
            reload();
        }
        return false;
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

    /**
     * The text of the column «Pagamento» for the renter (criterion 5):
     * «Pagato il gg/mm/aaaa · trattenuto fino alla conclusione» once the
     * booking is paid, empty before.
     */
    static String describePayment(Booking request) {
        return describePayment(request, HELD_FOR_RENTER);
    }

    /**
     * The same column in the tab «Richieste ricevute», for the owner
     * (criterion 6): «Pagato il gg/mm/aaaa · ti sarà versato alla conclusione
     * del noleggio». It is static and package-private so that the controller
     * of that tab uses it instead of writing the sentence a second time.
     */
    static String describePaymentToOwner(Booking request) {
        return describePayment(request, HELD_FOR_OWNER);
    }

    /**
     * The part the two sentences share: the date of the payment, in the same
     * gg/mm/aaaa format as every other date of the app, then the ending of
     * the reader. Not paid yet: empty cell.
     */
    private static String describePayment(Booking request, String ending) {
        // Not paid yet: empty cell.
        if (!request.isPaid()) {
            return "";
        }
        return PAID_ON + Forms.DATE_SHOWN.format(request.getPaidAt()) + ending;
    }

    /**
     * The summary of the payment (criterion 2): rental total, deposit and
     * total to pay, all read from the booking, i.e. the amounts saved when the
     * request was sent, not the current price of the item. Then the sentence
     * that the amount stays with the platform until the rental is concluded.
     */
    static String paymentSummary(Booking request) {
        return "Totale noleggio: " + ItemCard.formatEuro(request.getTotal()) + "\n"
                + "Cauzione: " + ItemCard.formatEuro(request.getDeposit()) + "\n"
                + "Totale da pagare: " + ItemCard.formatEuro(totalToPay(request)) + "\n\n"
                + HELD;
    }

    /**
     * The window opened by «Paga», not shown yet: {@link #onPay} shows it and
     * the tests only read it. It must be created on the JavaFX thread.
     */
    static Alert paymentDialog(Booking request) {
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, paymentSummary(request),
                CONFIRM_PAYMENT, CANCEL_PAYMENT);
        dialog.setTitle("Affittalo");
        dialog.setHeaderText("Paga il noleggio di «" + request.getItem().getTitle() + "»");
        Forms.applyStyle(dialog);
        return dialog;
    }

    /** The Italian label of the status, e.g. «In attesa», never the constant name. */
    static String describeStatus(BookingStatus status) {
        if (status == null) {
            return "";
        }
        return status.getLabel();
    }
}
