package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.service.BookingService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * The tab «Richieste ricevute» of «Il mio profilo» (task #176, user story #151).
 *
 * <p>The rows come from {@link BookingService#receivedRequests()}: the requests
 * for the listings of the user logged in, the most recent first (criterion 1).
 * Dates, status and amounts are shown with the same methods as the requests
 * sent, so the two tabs read the same way.
 *
 * <p>«Accetta» and «Rifiuta» follow the same pattern as «Paga» (task #195):
 * they work on the selected row and are enabled only when
 * {@link BookingService#canAnswer} says so, i.e. for a request «In attesa» of
 * one of the user's listings (criterion 2). The rules themselves stay in the
 * service: this class only calls it and shows what it answers.
 */
public class ReceivedRequestsController {

    static final String FXML_FILE = "richieste-ricevute.fxml";

    static final String NO_REQUESTS = "Non hai ricevuto richieste";

    @FXML
    private TableView<Booking> requestTable;

    @FXML
    private TableColumn<Booking, String> itemColumn;

    @FXML
    private TableColumn<Booking, String> renterColumn;

    @FXML
    private TableColumn<Booking, String> datesColumn;

    @FXML
    private TableColumn<Booking, String> totalColumn;

    @FXML
    private TableColumn<Booking, String> statusColumn;

    @FXML
    private TableColumn<Booking, String> paymentColumn;

    @FXML
    private Button acceptButton;

    @FXML
    private Button rejectButton;

    @FXML
    private Label doneLabel;

    @FXML
    private Label formError;

    private final BookingService booking;

    public ReceivedRequestsController(BookingService booking) {
        this.booking = booking;
    }

    @FXML
    private void initialize() {
        itemColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(row.getValue().getItem().getTitle()));
        renterColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                PublicProfileController.fullName(row.getValue().getRenter())));
        datesColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.describePeriod(row.getValue().getStartDate(), row.getValue().getEndDate())));
        // The owner sees the rental total: the deposit is not his money, the
        // platform gives it back to the renter at the end of the rental.
        totalColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                ItemCard.formatEuro(row.getValue().getTotal())));
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                MyRequestsController.describeStatus(row.getValue().getStatus())));
        // Criterion 6 of user story #164: the sentence written for the owner by
        // task #195, not the one of the renter.
        paymentColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                MyRequestsController.describePaymentToOwner(row.getValue())));
        requestTable.setPlaceholder(new Label(NO_REQUESTS));
        Forms.fitColumnsToContent(requestTable);

        // The buttons follow the selected row; after a reload nothing is
        // selected, so they are disabled again until the user picks a row.
        acceptButton.setDisable(true);
        rejectButton.setDisable(true);
        requestTable.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            boolean disabled = !booking.canAnswer(selected);
            acceptButton.setDisable(disabled);
            rejectButton.setDisable(disabled);
        });

        reload();
    }

    @FXML
    private void onAccept() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            accept(selected);
        }
    }

    /** «Rifiuta» asks for a confirmation first (criterion 7); with «Annulla» nothing changes. */
    @FXML
    private void onReject() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (Forms.confirm(requestTable.getScene().getWindow(), confirmReject(selected),
                "La richiesta passerà a «Rifiutata».")) {
            reject(selected);
        }
    }

    /**
     * Accepts the request and reloads the table. «Richiesta accettata» appears
     * only after the service has returned, i.e. after the database has saved
     * the change (criterion 8). Kept apart from {@link #onAccept} so that the
     * tests can call it without a window.
     *
     * @return true if the change was saved; false if the service refused it,
     *         and the reason is in the red label under the table
     */
    boolean accept(Booking selected) {
        Forms.hideError(doneLabel);
        Forms.hideError(formError);
        try {
            booking.accept(selected);
        } catch (BookingException refused) {
            // «Date già prenotate», «Non puoi accettare un noleggio che doveva
            // già iniziare»... (criteria 4 and 5): the request is still «In attesa».
            Forms.showError(formError, refused.getMessage());
            return false;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return false;
        }
        reload();
        Forms.showError(doneLabel, BookingService.REQUEST_ACCEPTED);
        return true;
    }

    /** As {@link #accept}, for «Rifiuta», after the confirmation. */
    boolean reject(Booking selected) {
        Forms.hideError(doneLabel);
        Forms.hideError(formError);
        try {
            booking.reject(selected);
        } catch (BookingException refused) {
            Forms.showError(formError, refused.getMessage());
            return false;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, unreachable.getMessage());
            return false;
        }
        reload();
        Forms.showError(doneLabel, BookingService.REQUEST_REJECTED);
        return true;
    }

    private void reload() {
        try {
            requestTable.getItems().setAll(booking.receivedRequests());
        } catch (DatabaseUnavailableException unreachable) {
            requestTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /** The question of the confirmation window of «Rifiuta». */
    static String confirmReject(Booking request) {
        return "Rifiutare la richiesta di " + PublicProfileController.fullName(request.getRenter())
                + " per «" + request.getItem().getTitle() + "»?";
    }
}
