package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.BookingService;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * The «Accetta» window of task #202 (user story #154, criteria 1, 2, 3, 4, 5
 * and 6), loaded from accetta.fxml with JavaFX started without windows
 * (Monocle). The BookingService is the real one, with mocked repositories:
 * {@link BookingService#acceptSummary} reads nothing from the database, so the
 * summary and the messages are exactly those of the application.
 *
 * <p>The request: 3 days of a karaoke at 20,00 € a day, 150,00 € of deposit.
 */
@DisplayName("«Accetta» window with the agreed price (task #202)")
class AcceptRequestWindowTest {

    private static final long TIMEOUT_SECONDS = 10;

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criteria 1 and 2: the field starts with the price of the request and the summary is shown")
    void prefilled() throws Exception {
        AcceptRequestController window = open();

        assertEquals("20,00", field(window).getText());
        assertSummary(window, "3 giorni", "20.00", "60.00", "150.00", "210.00");
        assertFalse(button(window).isDisable());
    }

    @Test
    @DisplayName("criteria 2 and 6: a lower price changes rental and total at once; the deposit stays")
    void lowerPrice() throws Exception {
        AcceptRequestController window = open();

        type(window, "15");

        assertSummary(window, "3 giorni", "15.00", "45.00", "150.00", "195.00");
        assertFalse(label(window, "priceError").isVisible());
    }

    @Test
    @DisplayName("criterion 3: 0 or a negative price → «Il prezzo deve essere maggiore di 0»")
    void notPositive() throws Exception {
        AcceptRequestController window = open();

        type(window, "0");
        assertRefused(window, "Il prezzo deve essere maggiore di 0");

        type(window, "-5");
        assertRefused(window, "Il prezzo deve essere maggiore di 0");
    }

    @Test
    @DisplayName("criterion 4: above the request → «Il prezzo concordato non può superare quello della richiesta»")
    void aboveTheRequest() throws Exception {
        AcceptRequestController window = open();

        type(window, "20,01");

        assertRefused(window, "Il prezzo concordato non può superare quello della richiesta");
    }

    @Test
    @DisplayName("criterion 5: an amount written badly or missing → «Inserisci un importo in euro, per esempio 12,50»")
    void writtenBadly() throws Exception {
        AcceptRequestController window = open();

        type(window, "dodici");
        assertRefused(window, "Inserisci un importo in euro, per esempio 12,50");

        type(window, "");
        assertRefused(window, "Inserisci un importo in euro, per esempio 12,50");

        type(window, "12,505");
        assertRefused(window, "Inserisci un importo in euro, per esempio 12,50");
    }

    @Test
    @DisplayName("«Conferma» keeps the price typed; nothing is kept for a wrong price or without «Conferma»")
    void confirm() throws Exception {
        AcceptRequestController window = open();
        assertEquals(Optional.empty(), window.agreedPrice());

        type(window, "0");
        assertFalse(onFx(window::confirm));
        assertEquals(Optional.empty(), window.agreedPrice());

        type(window, "15,50");
        assertTrue(onFx(window::confirm));
        assertEquals(0, new BigDecimal("15.50").compareTo(window.agreedPrice().orElseThrow()));
    }

    private static AcceptRequestController open() throws Exception {
        BookingService service = new BookingService(mock(BookingRepository.class), mock(ItemRepository.class),
                mock(AvailabilityRepository.class), mock(AuthService.class), mock(PlatformTransactionManager.class));
        AcceptRequestController window = new AcceptRequestController(service, request());
        onFx(() -> Navigator.load(AcceptRequestController.FXML_FILE, window));
        return window;
    }

    private static Booking request() {
        City aprilia = new City("Aprilia", "LT", new BigDecimal("41.594000"), new BigDecimal("12.654000"));
        User chiara = user(1L, "Chiara", "Romano", aprilia);
        User laura = user(2L, "Laura", "Bianchi", aprilia);
        Item karaoke = new Item("Karaoke completo con schermo", "Impianto karaoke", new BigDecimal("20.00"),
                new BigDecimal("150.00"), chiara, new Category("Feste ed eventi"), aprilia);
        LocalDate start = LocalDate.now().plusDays(10);
        return new Booking(karaoke, laura, start, start.plusDays(2));
    }

    private static User user(long id, String firstName, String lastName, City city) {
        User user = new User(firstName, lastName, firstName.toLowerCase() + "@example.com", "x".repeat(60), city);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static void type(AcceptRequestController window, String text) throws Exception {
        onFx(() -> {
            field(window).setText(text);
            return null;
        });
    }

    private static void assertSummary(AcceptRequestController window, String days, String price, String rental,
                                      String deposit, String total) {
        assertTrue(((VBox) ReflectionTestUtils.getField(window, "summaryBox")).isVisible());
        assertEquals(days, label(window, "daysLabel").getText());
        assertEquals(ItemCard.formatPricePerDay(new BigDecimal(price)), label(window, "pricePerDayLabel").getText());
        assertEquals(ItemCard.formatEuro(new BigDecimal(rental)), label(window, "rentalLabel").getText());
        assertEquals(ItemCard.formatEuro(new BigDecimal(deposit)), label(window, "depositLabel").getText());
        assertEquals(ItemCard.formatEuro(new BigDecimal(total)), label(window, "totalLabel").getText());
    }

    private static void assertRefused(AcceptRequestController window, String message) {
        Label error = label(window, "priceError");
        assertTrue(error.isVisible(), "«" + message + "» not shown");
        assertEquals(message, error.getText());
        assertFalse(((VBox) ReflectionTestUtils.getField(window, "summaryBox")).isVisible());
        assertTrue(button(window).isDisable());
    }

    private static TextField field(AcceptRequestController window) {
        return (TextField) ReflectionTestUtils.getField(window, "agreedPriceField");
    }

    private static Label label(AcceptRequestController window, String fxId) {
        return (Label) ReflectionTestUtils.getField(window, fxId);
    }

    private static Button button(AcceptRequestController window) {
        return (Button) ReflectionTestUtils.getField(window, "confirmButton");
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
}
