package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.ReviewService;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

/**
 * The button «Paga» and the column «Pagamento» of the sent requests
 * (task #195, user story #164, criteria 1, 2, 3, 5, 6), with the texts of
 * the payment held by the platform until the rental is concluded.
 *
 * <p>The screen is loaded from richieste.fxml as the app does, with JavaFX
 * started by Monocle headless (no window, see CardListScreenTest).
 * BookingService is a Mockito stub: the rules of the payment are already
 * tested in BookingPaymentTest (task #194), here we only check that the
 * screen follows what the service answers. The summary window is built but
 * never shown: showAndWait() would wait for a click that never comes.
 *
 * <p>Task #205 (user story #155, end of the rental) adds here the tests of
 * «Noleggio senza problemi», of the texts «Confermato dal proprietario» /
 * «Confermato dal noleggiatore» and of the sentences written once the rental
 * is concluded: «Cauzione restituita il gg/mm/aaaa» for the renter and
 * «Pagamento versato il gg/mm/aaaa» for the owner (criterion 12). They are
 * the last point of task #204, which had to wait for these methods.
 */
@DisplayName("«Paga» and «Noleggio senza problemi» in the sent requests (tasks #195 and #205)")
class MyRequestsPaymentTest {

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
            // Another test class started JavaFX in this JVM: it can only start once.
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criterion 1: «Paga» is disabled with no row, enabled only where canPay says yes")
    void buttonFollowsCanPay() throws Exception {
        Booking payable = confirmed();
        Booking pending = pending();
        BookingService service = service(List.of(payable, pending));
        when(service.canPay(payable)).thenReturn(true);
        MyRequestsController controller = screen(service);
        Button pay = button(controller);

        assertEquals(MyRequestsController.PAY_BUTTON, pay.getText());
        assertTrue(pay.isDisable(), "no row selected yet");

        assertFalse(onFx(() -> select(controller, payable).isDisable()), "confirmed and not paid");
        assertTrue(onFx(() -> select(controller, pending).isDisable()), "still «In attesa»");
    }

    @Test
    @DisplayName("criteria 2 and 3: amounts saved in the booking, the amount held by the platform, two buttons")
    void summaryWindow() throws Exception {
        Alert dialog = onFx(() -> MyRequestsController.paymentDialog(confirmed()));
        String text = dialog.getContentText();

        // 3 days at 20,00 € = 60,00 €, deposit 150,00 €: the copies kept in the booking.
        assertTrue(text.contains("Totale noleggio: " + ItemCard.formatEuro(new BigDecimal("60.00"))), text);
        assertTrue(text.contains("Cauzione: " + ItemCard.formatEuro(new BigDecimal("150.00"))), text);
        assertTrue(text.contains("Totale da pagare: " + ItemCard.formatEuro(new BigDecimal("210.00"))), text);
        assertTrue(text.contains("L'importo resta trattenuto dalla piattaforma fino alla conclusione del noleggio"),
                text);
        List<String> buttons = new ArrayList<>();
        for (ButtonType button : dialog.getButtonTypes()) {
            buttons.add(button.getText());
        }
        assertEquals(List.of("Conferma pagamento", "Annulla"), buttons);
    }

    @Test
    @DisplayName("criterion 5: after the payment the row shows «Pagato il gg/mm/aaaa · trattenuto fino alla conclusione»")
    void paidRowShowsTheDate() throws Exception {
        Booking row = confirmed();
        BookingService service = service(List.of(row));
        when(service.canPay(row)).thenReturn(true);
        Booking paid = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        when(service.pay(row)).thenReturn(paid);
        MyRequestsController controller = screen(service);
        when(service.myBookings()).thenReturn(List.of(paid));

        assertTrue(onFx(() -> {
            select(controller, row);
            return controller.pay(row);
        }));

        assertEquals("Pagato il 11/12/2026 · trattenuto fino alla conclusione", onFx(() -> paymentColumn(controller).getCellData(0)));
        assertTrue(button(controller).isDisable(), "the reload clears the selection");
    }

    @Test
    @DisplayName("criteria 5 and 6: the column «Pagamento», with one sentence for the renter and one for the owner")
    void paymentText() throws Exception {
        MyRequestsController controller = screen(service(List.of()));
        Booking paid = paidOn(confirmed(), LocalDateTime.of(2027, 1, 5, 9, 0));

        assertEquals("Pagamento", paymentColumn(controller).getText());
        assertEquals("Pagato il 05/01/2027 · trattenuto fino alla conclusione",
                MyRequestsController.describePayment(paid));
        assertEquals("Pagato il 05/01/2027 · ti sarà versato alla conclusione del noleggio",
                MyRequestsController.describePaymentToOwner(paid));
    }

    @Test
    @DisplayName("not paid yet: the cell is empty, for the renter and for the owner")
    void notPaidYet() {
        assertEquals("", MyRequestsController.describePayment(confirmed()));
        assertEquals("", MyRequestsController.describePaymentToOwner(confirmed()));
    }

    @Test
    @DisplayName("a refused payment shows the message in red and the table is not read again")
    void refused() throws Exception {
        Booking row = confirmed();
        BookingService service = service(List.of(row));
        when(service.pay(row)).thenThrow(new BookingException(null, "Puoi pagare solo i tuoi noleggi"));
        MyRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.pay(row)));

        Label error = (Label) ReflectionTestUtils.getField(controller, "formError");
        assertTrue(error.isVisible());
        assertEquals("Puoi pagare solo i tuoi noleggi", error.getText());
        verify(service, times(1)).myBookings();
    }

    @Test
    @DisplayName("database down: the error in red, «Pagamento registrato» is not shown")
    void databaseDown() throws Exception {
        Booking row = confirmed();
        BookingService service = service(List.of(row));
        when(service.pay(any())).thenThrow(new DatabaseUnavailableException(new RuntimeException()));
        MyRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.pay(row)));
        assertTrue(((Label) ReflectionTestUtils.getField(controller, "formError")).isVisible());
        verify(service, times(1)).myBookings();
    }

    // ============================================== end of the rental (task #205)

    @Test
    @DisplayName("criterion 12: paid and concluded → «Pagamento versato il gg/mm/aaaa» for the owner")
    void concludedForTheOwner() {
        Booking concluded = concludedOn(LocalDateTime.of(2026, 12, 24, 10, 15));

        assertEquals("Pagamento versato il 24/12/2026", MyRequestsController.describePaymentToOwner(concluded));
    }

    @Test
    @DisplayName("criterion 12: the same booking → «Cauzione restituita il gg/mm/aaaa» for the renter, same date")
    void concludedForTheRenter() {
        Booking concluded = concludedOn(LocalDateTime.of(2026, 12, 24, 10, 15));

        assertEquals("Cauzione restituita il 24/12/2026", MyRequestsController.describePayment(concluded));
    }

    @Test
    @DisplayName("criterion 12: paid but not concluded → neither of the two sentences, the money is still held")
    void paidNotConcludedYet() {
        // Only the owner has confirmed: the booking is still «Confermata».
        Booking paid = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        paid.confirmEndByOwner(LocalDate.of(2026, 12, 23));

        String renter = MyRequestsController.describePayment(paid);
        String owner = MyRequestsController.describePaymentToOwner(paid);
        assertFalse(renter.contains("Cauzione restituita"), renter);
        assertFalse(owner.contains("Pagamento versato"), owner);
        assertEquals("Pagato il 11/12/2026 · trattenuto fino alla conclusione", renter);
        assertEquals("Pagato il 11/12/2026 · ti sarà versato alla conclusione del noleggio", owner);
    }

    @Test
    @DisplayName("criterion 5: the column «Stato» says who has already confirmed the end")
    void whoHasConfirmed() {
        Booking byOwner = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        byOwner.confirmEndByOwner(LocalDate.of(2026, 12, 23));
        Booking byRenter = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        byRenter.confirmEndByRenter(LocalDate.of(2026, 12, 23));

        assertEquals("Confermata", MyRequestsController.describeRowStatus(confirmed()));
        assertEquals("Confermata · Confermato dal proprietario", MyRequestsController.describeRowStatus(byOwner));
        assertEquals("Confermata · Confermato dal noleggiatore", MyRequestsController.describeRowStatus(byRenter));
        // Criterion 6: with both confirmations only «Conclusa».
        assertEquals("Conclusa", MyRequestsController.describeRowStatus(concludedOn(LocalDateTime.now())));
    }

    @Test
    @DisplayName("criterion 4: the question of the confirmation names the item")
    void noProblemsQuestion() {
        assertEquals("Confermi che il noleggio di «Karaoke completo con schermo» si è concluso senza problemi?",
                MyRequestsController.confirmNoProblems(confirmed()));
    }

    @Test
    @DisplayName("criterion 2: «Noleggio senza problemi» disabled with no row, enabled only where canConfirmEnd says yes")
    void noProblemsFollowsCanConfirmEnd() throws Exception {
        Booking started = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        Booking pending = pending();
        BookingService service = service(List.of(started, pending));
        when(service.canConfirmEnd(started)).thenReturn(true);
        MyRequestsController controller = screen(service);
        Button noProblems = noProblemsButton(controller);

        assertEquals("Noleggio senza problemi", noProblems.getText());
        assertTrue(noProblems.isDisable(), "no row selected yet");

        assertFalse(onFx(() -> selectForEnd(controller, started).isDisable()), "paid and started");
        assertTrue(onFx(() -> selectForEnd(controller, pending).isDisable()), "still «In attesa»");
    }

    @Test
    @DisplayName("criterion 11: a «Confermata» booking not paid yet → «Il noleggio non è stato ancora pagato»")
    void notPaidMessage() throws Exception {
        Booking notPaid = confirmed();
        Booking paid = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        MyRequestsController controller = screen(service(List.of(notPaid, paid)));
        Label error = (Label) ReflectionTestUtils.getField(controller, "formError");

        onFx(() -> selectForEnd(controller, notPaid));
        assertTrue(noProblemsButton(controller).isDisable());
        assertTrue(error.isVisible());
        assertEquals("Il noleggio non è stato ancora pagato", error.getText());

        // On a paid row the message goes away.
        onFx(() -> selectForEnd(controller, paid));
        assertFalse(error.isVisible());
    }

    @Test
    @DisplayName("criteria 5 and 8: confirmed → table read again, then «Conferma registrata»")
    void confirmEndSaved() throws Exception {
        Booking row = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        BookingService service = service(List.of(row));
        MyRequestsController controller = screen(service);

        assertTrue(onFx(() -> controller.confirmEnd(row)));

        verify(service).confirmEnd(row);
        verify(service, times(2)).myBookings();
        Label done = (Label) ReflectionTestUtils.getField(controller, "doneLabel");
        assertTrue(done.isVisible());
        assertEquals("Conferma registrata", done.getText());
        assertTrue(noProblemsButton(controller).isDisable(), "the reload clears the selection");
    }

    @Test
    @DisplayName("criteria 7 and 8: refused by the service → its message in red, no «Conferma registrata»")
    void confirmEndRefused() throws Exception {
        Booking row = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        BookingService service = service(List.of(row));
        when(service.confirmEnd(row)).thenThrow(new BookingException(null, "Puoi confermare solo i tuoi noleggi"));
        MyRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.confirmEnd(row)));

        Label error = (Label) ReflectionTestUtils.getField(controller, "formError");
        assertTrue(error.isVisible());
        assertEquals("Puoi confermare solo i tuoi noleggi", error.getText());
        assertFalse(((Label) ReflectionTestUtils.getField(controller, "doneLabel")).isVisible());
        verify(service, times(1)).myBookings();
    }

    @Test
    @DisplayName("criterion 8: database down → the error in red, no «Conferma registrata»")
    void confirmEndDatabaseDown() throws Exception {
        Booking row = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        BookingService service = service(List.of(row));
        when(service.confirmEnd(any())).thenThrow(new DatabaseUnavailableException(new RuntimeException()));
        MyRequestsController controller = screen(service);

        assertFalse(onFx(() -> controller.confirmEnd(row)));

        assertTrue(((Label) ReflectionTestUtils.getField(controller, "formError")).isVisible());
        assertFalse(((Label) ReflectionTestUtils.getField(controller, "doneLabel")).isVisible());
        verify(service, times(1)).myBookings();
    }

    // =================================================================== helpers

    @Test
    @DisplayName("a double click on a request opens its item; a single click does nothing")
    void doubleClickOpensTheItem() throws Exception {
        Booking request = pending();
        AtomicReference<Item> opened = new AtomicReference<>();
        MyRequestsController controller = screen(service(List.of(request)));
        controller.setOnItemSelected(item -> opened.set(item));

        //Un clic: solo selezione, nessun articolo aperto
        onFx(() -> {
            firstRow(table(controller)).fireEvent(click(1));
            return null;
        });
        assertNull(opened.get());

        //Doppio clic: si apre l'articolo della richiesta
        onFx(() -> {
            firstRow(table(controller)).fireEvent(click(2));
            return null;
        });
        assertSame(request.getItem(), opened.get());
    }

    private static BookingService service(List<Booking> rows) {
        BookingService service = mock(BookingService.class);
        when(service.myBookings()).thenReturn(rows);
        return service;
    }

    private static MyRequestsController screen(BookingService service) throws Exception {
        MyRequestsController controller = new MyRequestsController(service, mock(ReviewService.class));
        onFx(() -> Navigator.load(MyRequestsController.FXML_FILE, controller));
        return controller;
    }

    /** A request for 3 days of a karaoke at 20,00 € a day with 150,00 € of deposit. */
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

    /** Sets the payment date directly, so the expected text does not depend on today. */
    private static Booking paidOn(Booking booking, LocalDateTime when) {
        ReflectionTestUtils.setField(booking, "paidAt", when);
        return booking;
    }

    /**
     * A paid booking concluded by both confirmations, as BookingService does
     * (task #203), then with depositReturnedAt set to a fixed moment, so the
     * expected text does not depend on today.
     */
    private static Booking concludedOn(LocalDateTime when) {
        Booking booking = paidOn(confirmed(), LocalDateTime.of(2026, 12, 11, 16, 30));
        LocalDate afterTheStart = LocalDate.of(2026, 12, 23);
        booking.confirmEndByOwner(afterTheStart);
        booking.confirmEndByRenter(afterTheStart);
        ReflectionTestUtils.setField(booking, "depositReturnedAt", when);
        return booking;
    }

    @SuppressWarnings("unchecked")
    private static TableView<Booking> table(MyRequestsController controller) {
        return (TableView<Booking>) ReflectionTestUtils.getField(controller, "requestTable");
    }

    @SuppressWarnings("unchecked")
    private static TableColumn<Booking, String> paymentColumn(MyRequestsController controller) {
        return (TableColumn<Booking, String>) ReflectionTestUtils.getField(controller, "paymentColumn");
    }

    private static Button button(MyRequestsController controller) {
        return (Button) ReflectionTestUtils.getField(controller, "payButton");
    }

    /** Selects the row as a click would, and returns «Paga» to read its state. */
    private static Button select(MyRequestsController controller, Booking row) {
        table(controller).getSelectionModel().select(row);
        return button(controller);
    }

    private static Button noProblemsButton(MyRequestsController controller) {
        return (Button) ReflectionTestUtils.getField(controller, "noProblemsButton");
    }

    /** Selects the row as a click would, and returns «Noleggio senza problemi». */
    private static Button selectForEnd(MyRequestsController controller, Booking row) {
        table(controller).getSelectionModel().select(row);
        return noProblemsButton(controller);
    }

    /** Runs the code on the JavaFX thread, as the app does, and returns its result. */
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

    //La prima riga della tabella, creata come la crea JavaFX
    private static TableRow<Booking> firstRow(TableView<Booking> table) {
        TableRow<Booking> row = table.getRowFactory().call(table);
        row.updateTableView(table);
        row.updateIndex(0);
        return row;
    }

    private static MouseEvent click(int count) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, count,
                false, false, false, false, true, false, false, true, false, true, null);
    }
}
