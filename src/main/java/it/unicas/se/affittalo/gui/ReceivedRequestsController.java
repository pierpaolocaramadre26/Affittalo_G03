package it.unicas.se.affittalo.gui;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.ReviewService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.stage.Modality;
import javafx.stage.Stage;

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
 *
 * <p>Task #205 (user story #155) adds «Oggetto restituito», the owner's half
 * of the end of the rental: the renter has «Noleggio senza problemi» in
 * «Richieste inviate». Same pattern again: enabled only when
 * {@link BookingService#canConfirmEnd} says so (criterion 1), a confirmation
 * window first (criterion 3), «Conferma registrata» only after the service
 * has saved (criterion 8). The texts of the rows come from the static methods
 * of {@link MyRequestsController}, so the two tabs write the same sentences.
 *
 * <p>Task #209 (user story #160, criterion 2): «Recensisci», for the owner
 * to review the renter of a concluded rental. Enabled only when
 * {@link ReviewService#canReview} says so; it opens the same window of
 * {@link ReviewController} as the tab «Richieste inviate».
 */
public class ReceivedRequestsController {

    static final String FXML_FILE = "richieste-ricevute.fxml";

    static final String NO_REQUESTS = "Non hai ricevuto richieste";

    static final String RETURNED_BUTTON = "Oggetto restituito";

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
    private Button returnedButton;

    @FXML
    private Button reviewButton;

    @FXML
    private Label doneLabel;

    @FXML
    private Label formError;

    private final BookingService booking;
    private final ReviewService reviews;

    private Consumer<Item> itemSelected = item -> { };

    public ReceivedRequestsController(BookingService booking, ReviewService reviews) {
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
        renterColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                PublicProfileController.fullName(row.getValue().getRenter())));
        datesColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                AvailabilityController.describePeriod(row.getValue().getStartDate(), row.getValue().getEndDate())));
        // The owner sees the rental total: the deposit is not his money, the
        // platform gives it back to the renter at the end of the rental.
        totalColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                ItemCard.formatEuro(row.getValue().getTotal())));
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                MyRequestsController.describeRowStatus(row.getValue())));
        // Task #216: the same text, shown as a coloured pill.
        statusColumn.setCellFactory(column -> new StatusCell());
        // Criterion 6 of user story #164: the sentence written for the owner by
        // task #195, not the one of the renter.
        paymentColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                MyRequestsController.describePaymentToOwner(row.getValue())));
        requestTable.setPlaceholder(new Label(NO_REQUESTS));
        Forms.fitColumnsToContent(requestTable);
        //Doppio clic su una richiesta: si apre l'articolo richiesto
        Forms.onDoubleClick(requestTable, row -> itemSelected.accept(row.getItem()));

        // The buttons follow the selected row; after a reload nothing is
        // selected, so they are disabled again until the user picks a row.
        acceptButton.setDisable(true);
        rejectButton.setDisable(true);
        returnedButton.setDisable(true);
        reviewButton.setDisable(true);
        requestTable.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            boolean disabled = !booking.canAnswer(selected);
            acceptButton.setDisable(disabled);
            rejectButton.setDisable(disabled);
            returnedButton.setDisable(!booking.canConfirmEnd(selected));
            // Task #209, criterion 2: «Recensisci» only on a concluded rental.
            reviewButton.setDisable(!reviews.canReview(selected));
            // Criterion 11: on a booking not paid yet, the reason why
            // «Oggetto restituito» is disabled.
            MyRequestsController.showNotPaid(formError, selected);
        });

        reload();
    }

    /**
     * Task #202 (user story #154): «Accetta» first asks for the agreed price in
     * its own window; only after «Conferma» is the request accepted, at that
     * price. With «Annulla» nothing changes.
     */
    @FXML
    private void onAccept() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            askAgreedPrice(selected).ifPresent(price -> accept(selected, price));
        }
    }

    /** Opens the window of accetta.fxml in front of the profile and waits for it to close. */
    private Optional<BigDecimal> askAgreedPrice(Booking selected) {
        AcceptRequestController window = new AcceptRequestController(booking, selected);
        Stage stage = new Stage();
        stage.initOwner(requestTable.getScene().getWindow());
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(AcceptRequestController.WINDOW_TITLE);
        Scene scene = new Scene(Navigator.load(AcceptRequestController.FXML_FILE, window));
        scene.getStylesheets().add(Navigator.styleSheet());
        stage.setScene(scene);
        stage.showAndWait();
        return window.agreedPrice();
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
     * «Oggetto restituito» (task #205) asks for a confirmation first with the
     * question of criterion 3; with «Annulla» nothing changes.
     */
    @FXML
    private void onReturned() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (Forms.confirm(requestTable.getScene().getWindow(), confirmReturned(selected),
                MyRequestsController.BOTH_MUST_CONFIRM)) {
            confirmEnd(selected);
        }
    }

    /** «Recensisci» (task #209): the owner reviews the renter of the selected rental. */
    @FXML
    private void onReview() {
        Booking selected = requestTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            ReviewController.open(requestTable.getScene().getWindow(), reviews, selected, false);
        }
    }

    /**
     * Accepts the request and reloads the table. «Richiesta accettata» appears
     * only after the service has returned, i.e. after the database has saved
     * the change (criterion 8). Kept apart from {@link #onAccept} so that the
     * tests can call it without a window. Since task #202 it accepts at the
     * agreed price chosen in the window (user story #154, criteria 7 and 9).
     *
     * @return true if the change was saved; false if the service refused it,
     *         and the reason is in the red label under the table
     */
    boolean accept(Booking selected, BigDecimal agreedPrice) {
        Forms.hideError(doneLabel);
        Forms.hideError(formError);
        try {
            booking.accept(selected, agreedPrice);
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

    /**
     * As {@link #accept}, for «Oggetto restituito», after the confirmation.
     * The reload shows «Confermato dal proprietario» in the row (or
     * «Conclusa» if the renter had already confirmed) and, with no row
     * selected, the button is disabled again (criterion 5).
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
            // The row was out of date: the reload shows the saved state.
            reload();
            return false;
        }
        reload();
        Forms.showError(doneLabel, BookingService.END_CONFIRMED);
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

    /** The question of the confirmation window of «Oggetto restituito» (criterion 3). */
    static String confirmReturned(Booking request) {
        return "Confermi che «" + request.getItem().getTitle() + "» ti è stato restituito?";
    }
}
