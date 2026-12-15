package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.BookingService;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/**
 * The tab «Richieste ricevute» (task #176, user story #151), loaded from
 * richieste-ricevute.fxml as the app does, with JavaFX started without windows
 * (Monocle) and BookingService replaced by a Mockito mock.
 */
@DisplayName("«Richieste ricevute» (task #176)")
class ReceivedRequestsScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criterion 1: item, renter, dates, total, status and payment, in the order of the service")
    void columns() throws Exception {
        Booking older = pending();
        Booking newer = confirmed();
        ReceivedRequestsController controller = screen(service(List.of(newer, older)));
        TableView<Booking> table = table(controller);

        assertEquals(List.of("Oggetto", "Noleggiatore", "Date del noleggio", "Totale", "Stato", "Pagamento"),
                columnTitles(table));
        assertEquals(List.of(newer, older), table.getItems());
        assertEquals("Karaoke completo con schermo", cell(controller, "itemColumn", 1));
        assertEquals("Laura Bianchi", cell(controller, "renterColumn", 1));
        assertEquals(AvailabilityController.describePeriod(older.getStartDate(), older.getEndDate()),
                cell(controller, "datesColumn", 1));
        assertEquals(ItemCard.formatEuro(new BigDecimal("60.00")), cell(controller, "totalColumn", 1));
        assertEquals("In attesa", cell(controller, "statusColumn", 1));
        assertEquals("Confermata", cell(controller, "statusColumn", 0));
        assertEquals("", cell(controller, "paymentColumn", 1));
    }

    @Test
    @DisplayName("user story #164, criterion 6: a paid booking shows the sentence for the owner")
    void paidBookingForTheOwner() throws Exception {
        Booking paid = confirmed();
        ReflectionTestUtils.setField(paid, "paidAt", LocalDateTime.of(2026, 12, 11, 16, 30));
        ReceivedRequestsController controller = screen(service(List.of(paid)));

        assertEquals("Pagato il 11/12/2026 · ti sarà versato alla conclusione del noleggio",
                cell(controller, "paymentColumn", 0));
    }

    @Test
    @DisplayName("the owner has no «Paga»: only «Accetta» and «Rifiuta» under the table")
    void noPayButton() throws Exception {
        BookingService service = service(List.of());
        ReceivedRequestsController controller = new ReceivedRequestsController(service);
        Parent view = onFx(() -> Navigator.load(ReceivedRequestsController.FXML_FILE, controller));

        assertNull(view.lookup("#payButton"));
        assertEquals("Accetta", button(controller, "acceptButton").getText());
        assertEquals("Rifiuta", button(controller, "rejectButton").getText());
    }

    @Test
    @DisplayName("criterion 2: «Accetta» and «Rifiuta» disabled with no row, enabled only where canAnswer says yes")
    void buttonsFollowCanAnswer() throws Exception {
        Booking waiting = pending();
        Booking done = confirmed();
        BookingService service = service(List.of(waiting, done));
        when(service.canAnswer(waiting)).thenReturn(true);
        ReceivedRequestsController controller = screen(service);
        Button accept = button(controller, "acceptButton");
        Button reject = button(controller, "rejectButton");

        assertTrue(accept.isDisable());
        assertTrue(reject.isDisable());

        onFx(() -> {
            table(controller).getSelectionModel().select(waiting);
            return null;
        });
        assertFalse(accept.isDisable());
        assertFalse(reject.isDisable());

        onFx(() -> {
            table(controller).getSelectionModel().select(done);
            return null;
        });
        assertTrue(accept.isDisable());
        assertTrue(reject.isDisable());
    }

    @Test
    @DisplayName("criteria 3 and 8: accepted → table read again, then «Richiesta accettata»")
    void accept() throws Exception {
        Booking waiting = pending();
        BookingService service = service(List.of(waiting));
        ReceivedRequestsController controller = screen(service);
        Booking saved = confirmed();
        when(service.receivedRequests()).thenReturn(List.of(saved));

        assertTrue(onFx(() -> controller.accept(waiting)));

        verify(service).accept(waiting);
        verify(service, times(2)).receivedRequests();
        assertEquals(List.of(saved), table(controller).getItems());
        assertShown(label(controller, "doneLabel"), "Richiesta accettata");
        assertFalse(label(controller, "formError").isVisible());
    }

    @Test
    @DisplayName("criteria 4 and 8: refused by the service → its message, no «Richiesta accettata», table untouched")
    void acceptRefused() throws Exception {
        Booking waiting = pending();
        BookingService service = service(List.of(waiting));
        when(service.accept(waiting)).thenThrow(new BookingException(null, "Date già prenotate"));
        ReceivedRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.accept(waiting)));

        assertShown(label(controller, "formError"), "Date già prenotate");
        assertFalse(label(controller, "doneLabel").isVisible());
        verify(service, times(1)).receivedRequests();
        assertEquals(List.of(waiting), table(controller).getItems());
    }

    @Test
    @DisplayName("criterion 8: database not reachable → the usual message and no «Richiesta accettata»")
    void acceptDatabaseDown() throws Exception {
        Booking waiting = pending();
        BookingService service = service(List.of(waiting));
        when(service.accept(waiting))
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));
        ReceivedRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.accept(waiting)));

        assertShown(label(controller, "formError"), DatabaseUnavailableException.MESSAGE);
        assertFalse(label(controller, "doneLabel").isVisible());
    }

    @Test
    @DisplayName("criteria 7 and 8: rejected → table read again, then «Richiesta rifiutata»")
    void reject() throws Exception {
        Booking waiting = pending();
        BookingService service = service(List.of(waiting));
        ReceivedRequestsController controller = screen(service);

        assertTrue(onFx(() -> controller.reject(waiting)));

        verify(service).reject(waiting);
        verify(service, never()).accept(waiting);
        verify(service, times(2)).receivedRequests();
        assertShown(label(controller, "doneLabel"), "Richiesta rifiutata");
    }

    @Test
    @DisplayName("criterion 7: the question of the confirmation names the renter and the item")
    void confirmationQuestion() {
        assertEquals("Rifiutare la richiesta di Laura Bianchi per «Karaoke completo con schermo»?",
                ReceivedRequestsController.confirmReject(pending()));
    }

    @Test
    @DisplayName("criterion 10: no request received → «Non hai ricevuto richieste»")
    void emptyTable() throws Exception {
        ReceivedRequestsController controller = screen(service(List.of()));

        assertTrue(table(controller).getItems().isEmpty());
        assertEquals("Non hai ricevuto richieste", ((Label) table(controller).getPlaceholder()).getText());
    }

    private static BookingService service(List<Booking> received) {
        BookingService service = mock(BookingService.class);
        when(service.receivedRequests()).thenReturn(received);
        return service;
    }

    private static ReceivedRequestsController screen(BookingService service) throws Exception {
        ReceivedRequestsController controller = new ReceivedRequestsController(service);
        onFx(() -> Navigator.load(ReceivedRequestsController.FXML_FILE, controller));
        return controller;
    }

    /** A request from Laura for 3 days of Chiara's karaoke at 20,00 € a day, 150,00 € of deposit. */
    private static Booking pending() {
        City aprilia = new City("Aprilia", "LT", new BigDecimal("41.594000"), new BigDecimal("12.654000"));
        User chiara = new User("Chiara", "Romano", "chiara@example.com", "hash", aprilia);
        User laura = new User("Laura", "Bianchi", "laura@example.com", "hash", aprilia);
        Item karaoke = new Item("Karaoke completo con schermo", "Impianto karaoke", new BigDecimal("20.00"),
                new BigDecimal("150.00"), chiara, new Category("Feste ed eventi"), aprilia);
        LocalDate start = LocalDate.of(2026, 12, 20);
        return new Booking(karaoke, laura, start, start.plusDays(2));
    }

    private static Booking confirmed() {
        Booking booking = pending();
        booking.confirm();
        return booking;
    }

    @SuppressWarnings("unchecked")
    private static TableView<Booking> table(ReceivedRequestsController controller) {
        return (TableView<Booking>) ReflectionTestUtils.getField(controller, "requestTable");
    }

    @SuppressWarnings("unchecked")
    private static String cell(ReceivedRequestsController controller, String column, int row) throws Exception {
        TableColumn<Booking, String> found =
                (TableColumn<Booking, String>) ReflectionTestUtils.getField(controller, column);
        return onFx(() -> found.getCellData(row));
    }

    private static Button button(ReceivedRequestsController controller, String fxId) {
        return (Button) ReflectionTestUtils.getField(controller, fxId);
    }

    private static Label label(ReceivedRequestsController controller, String fxId) {
        return (Label) ReflectionTestUtils.getField(controller, fxId);
    }

    private static void assertShown(Label label, String text) {
        assertTrue(label.isVisible(), "«" + text + "» not shown");
        assertEquals(text, label.getText());
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    /** The titles of the columns, from left to right. */
    private static List<String> columnTitles(TableView<Booking> table) {
        List<String> titles = new ArrayList<>();
        for (TableColumn<Booking, ?> column : table.getColumns()) {
            titles.add(column.getText());
        }
        return titles;
    }
}
