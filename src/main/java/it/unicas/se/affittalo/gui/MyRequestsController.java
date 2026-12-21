package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.ReviewService;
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
 *
 * <p>Task #205 (user story #155, end of the rental) adds «Noleggio senza
 * problemi» next to «Paga». It follows the same pattern: it works on the
 * selected row and is enabled only when {@link BookingService#canConfirmEnd}
 * says so (criterion 2). The tab «Richieste ricevute» has the twin button
 * «Oggetto restituito» for the owner, and it reuses the static methods of
 * this class, so the two tabs write the same sentences:
 * <ul>
 *   <li>{@link #describeRowStatus}: «Confermato dal proprietario» or
 *       «Confermato dal noleggiatore» after the status (criterion 5);</li>
 *   <li>{@link #showNotPaid}: «Il noleggio non è stato ancora pagato» under
 *       the table (criterion 11);</li>
 *   <li>{@link #describePayment} and {@link #describePaymentToOwner}:
 *       «Cauzione restituita il gg/mm/aaaa» and «Pagamento versato il
 *       gg/mm/aaaa» once the rental is concluded (criterion 12).</li>
 * </ul>
 *
 * <p>Task #209 (user story #160, criterion 2) adds «Recensisci», the third
 * button under the table, with the same pattern again: it works on the
 * selected row and is enabled only when {@link ReviewService#canReview}
 * says so, i.e. for a «Conclusa» rental of the user. It opens the window of
 * {@link ReviewController}, where the renter reviews the owner. The tab
 * «Richieste ricevute» has the same button for the owner.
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

    // Texts of the end of the rental (task #205, user story #155). Also used
    // by ReceivedRequestsController, so each sentence exists only once.
    static final String NO_PROBLEMS_BUTTON = "Noleggio senza problemi";
    static final String CONFIRMED_BY_OWNER = " · Confermato dal proprietario";
    static final String CONFIRMED_BY_RENTER = " · Confermato dal noleggiatore";
    static final String BOTH_MUST_CONFIRM =
            "Il noleggio si conclude quando hanno confermato sia il proprietario sia il noleggiatore.";

    // Criterion 12: what the column «Pagamento» says once the rental is
    // concluded. The renter gets the deposit back, the owner gets the money.
    static final String DEPOSIT_RETURNED_ON = "Cauzione restituita il ";
    static final String PAID_OUT_ON = "Pagamento versato il ";

    // Task #209: the button of the review, the same text in both tabs.
    static final String REVIEW_BUTTON = "Recensisci";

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
    private Button noProblemsButton;

    @FXML
    private Button reviewButton;

    @FXML
    private Label doneLabel;

    @FXML
    private Label formError;

    private final BookingService booking;
    private final ReviewService reviews;

    private Consumer<Item> itemSelected = item -> { };

    public MyRequestsController(BookingService booking, ReviewService reviews) {
        this.booking = booking;
        this.reviews = reviews;
    }

    //Cosa fa il doppio clic su una richiesta: Navigator apre l'articolo
    public void setOnItemSelected(Consumer<Item> handler) {
        if (handler == null) {
            itemSelected = item -> { };
        } else {
            itemSelected = handler;
        }
    }

    @FXML
    private void initialize() {
        itemColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(row.getValue().getItem().getTitle()));
        datesColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.describePeriod(row.getValue().getStartDate(), row.getValue().getEndDate())));
        totalColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(ItemCard.formatEuro(totalToPay(row.getValue()))));
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(describeRowStatus(row.getValue())));
        // Task #216: the same text, shown as a coloured pill.
        statusColumn.setCellFactory(column -> new StatusCell());
        paymentColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(describePayment(row.getValue())));
        requestTable.setPlaceholder(new Label(NO_REQUESTS));
        // Columns as wide as their text, horizontal scroll bar if they do not fit.
        Forms.fitColumnsToContent(requestTable);
        //Doppio clic su una richiesta: si apre l'articolo richiesto
        Forms.onDoubleClick(requestTable, row -> itemSelected.accept(row.getItem()));

        // «Paga» and «Noleggio senza problemi» follow the selected row: every
        // time the selection changes the service decides again. With no row
        // selected (also right after a reload, which replaces all the rows)
        // both buttons are disabled.
        payButton.setDisable(true);
        noProblemsButton.setDisable(true);
        reviewButton.setDisable(true);
        requestTable.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            payButton.setDisable(!booking.canPay(selected));
            noProblemsButton.setDisable(!booking.canConfirmEnd(selected));
            // Task #209, criterion 2: «Recensisci» only on a concluded rental.
            reviewButton.setDisable(!reviews.canReview(selected));
            // Criterion 11: on a booking not paid yet, the reason why the
            // button of the end of the rental is disabled.
            showNotPaid(formError, selected);
        });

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

    /**
     * «Noleggio senza problemi» (task #205): asks for a confirmation with the
     * question of criterion 4 and, only with «OK», asks the service to save
     * it. With «Annulla» or the X nothing changes.
     */
    @FXML
    private void onNoProblems() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (Forms.confirm(requestTable.getScene().getWindow(), confirmNoProblems(selected), BOTH_MUST_CONFIRM)) {
            confirmEnd(selected);
        }
    }

    /**
     * Saves the confirmation of the renter and reloads the table, so the row
     * shows «Confermato dal noleggiatore» (or «Conclusa» if the owner had
     * already confirmed) and the button is disabled again (criterion 5).
     * «Conferma registrata» appears only after the service has returned, i.e.
     * after the database has saved the change (criterion 8). Kept apart from
     * {@link #onNoProblems} so that the tests can call it without a window.
     *
     * @return true if the confirmation was saved; false if the service
     *         refused it, and the reason is in the red label under the table
     */
    boolean confirmEnd(Booking selected) {
        Forms.hideError(doneLabel);
        Forms.hideError(formError);
        try {
            booking.confirmEnd(selected);
        } catch (BookingException refused) {
            // «Puoi confermare solo i tuoi noleggi» or «Il noleggio non è
            // stato ancora pagato» (criteria 7 and 11).
            Forms.showError(formError, refused.getMessage());
            return false;
        } catch (DatabaseUnavailableException unreachable) {
            // The service rolled back: nothing has changed (criterion 8).
            Forms.showError(formError, unreachable.getMessage());
            return false;
        } catch (IllegalStateException outOfDate) {
            // The row was out of date (e.g. already confirmed from another
            // session): the reload shows the state saved in the database.
            reload();
            return false;
        }
        reload();
        Forms.showError(doneLabel, BookingService.END_CONFIRMED);
        return true;
    }

    /**
     * «Recensisci» (task #209): opens the review window for the selected
     * rental, where the renter reviews the owner. The window shows
     * «Recensione pubblicata» itself; the table does not change, so it is
     * not read again.
     */
    @FXML
    private void onReview() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            ReviewController.open(requestTable.getScene().getWindow(), reviews, selected, true);
        }
    }

    private void reload() {
        Forms.hideError(doneLabel);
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
     * booking is paid, empty before. Once the rental is concluded, «Cauzione
     * restituita il gg/mm/aaaa» (task #205, criterion 12 of user story #155).
     */
    static String describePayment(Booking request) {
        return describePayment(request, HELD_FOR_RENTER, DEPOSIT_RETURNED_ON);
    }

    /**
     * The same column in the tab «Richieste ricevute», for the owner
     * (criterion 6): «Pagato il gg/mm/aaaa · ti sarà versato alla conclusione
     * del noleggio», and «Pagamento versato il gg/mm/aaaa» once the rental is
     * concluded (task #205). It is static and package-private so that the
     * controller of that tab uses it instead of writing the sentence a
     * second time.
     */
    static String describePaymentToOwner(Booking request) {
        return describePayment(request, HELD_FOR_OWNER, PAID_OUT_ON);
    }

    /**
     * The part the two readers share. Three cases:
     * <ol>
     *   <li>not paid yet: empty cell;</li>
     *   <li>paid and concluded: the money has been handed out, so the
     *       sentence of the end (for example «Cauzione restituita il») with
     *       the date of depositReturnedAt, saved by Booking when the booking
     *       became COMPLETED (task #203);</li>
     *   <li>paid, not concluded yet: the date of the payment, then the
     *       ending of the reader (the money is still held).</li>
     * </ol>
     * Every date in the same gg/mm/aaaa format as the rest of the app.
     */
    private static String describePayment(Booking request, String ending, String concludedText) {
        // Not paid yet: empty cell.
        if (!request.isPaid()) {
            return "";
        }
        // Concluded: the amount held by the platform has been handed out.
        if (request.getStatus() == BookingStatus.COMPLETED && request.getDepositReturnedAt() != null) {
            return concludedText + Forms.DATE_SHOWN.format(request.getDepositReturnedAt());
        }
        return PAID_ON + Forms.DATE_SHOWN.format(request.getPaidAt()) + ending;
    }

    /**
     * The text of the column «Stato» (task #205, criterion 5): the Italian
     * label of the status and, while the booking is still «Confermata», who
     * has already confirmed the end of the rental, for example «Confermata ·
     * Confermato dal proprietario». Used by both tabs, so the owner and the
     * renter read the same row in the same way.
     */
    static String describeRowStatus(Booking request) {
        String text = describeStatus(request.getStatus());
        // Once both have confirmed the booking is «Conclusa»: nothing to add.
        if (request.getStatus() != BookingStatus.CONFIRMED) {
            return text;
        }
        if (request.isOwnerConfirmedEnd()) {
            text = text + CONFIRMED_BY_OWNER;
        }
        if (request.isRenterConfirmedEnd()) {
            text = text + CONFIRMED_BY_RENTER;
        }
        return text;
    }

    /**
     * Criterion 11: when the selected row is a «Confermata» booking not paid
     * yet, the red label under the table says «Il noleggio non è stato
     * ancora pagato», the reason why «Oggetto restituito» and «Noleggio senza
     * problemi» are disabled. On any other row (or with no row) the label is
     * hidden. Static so that both tabs call it with their own label.
     */
    static void showNotPaid(Label formError, Booking selected) {
        if (selected != null && selected.getStatus() == BookingStatus.CONFIRMED && !selected.isPaid()) {
            Forms.showError(formError, BookingService.NOT_PAID);
        } else {
            Forms.hideError(formError);
        }
    }

    /** The question of the confirmation window of «Noleggio senza problemi» (criterion 4). */
    static String confirmNoProblems(Booking request) {
        return "Confermi che il noleggio di «" + request.getItem().getTitle() + "» si è concluso senza problemi?";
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

    /** The style class shared by the pills of the column «Stato» (task #216). */
    static final String PILL_STYLE = "stato";

    /**
     * The colour of the pill of a status (task #216): «stato-pending»,
     * «stato-in-progress», ..., one class per status, defined in stile.css.
     */
    static String statusStyle(BookingStatus status) {
        if (status == null) {
            return PILL_STYLE;
        }
        return PILL_STYLE + "-" + status.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** The Italian label of the status, e.g. «In attesa», never the constant name. */
    static String describeStatus(BookingStatus status) {
        if (status == null) {
            return "";
        }
        return status.getLabel();
    }
}
