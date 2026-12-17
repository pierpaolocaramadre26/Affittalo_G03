package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ReviewException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;

/**
 * The screens of the reviews (task #209, user story #160, criteria 2, 8, 9
 * and 10): «Recensisci» in the two tabs of the requests, the review window
 * with five stars and the section «Recensioni» of the public profile.
 *
 * <p>JavaFX runs headless with Monocle, as in MyRequestsPaymentTest, and
 * ReviewService is a Mockito mock: its rules are tested by tasks #207 and
 * #208, here we check that the screens show what it answers. The review
 * window is loaded from recensione.fxml but never shown, so no click is
 * needed: the tests press the stars with fire() and call publish().
 */
@DisplayName("#209 Finestra della recensione e voto medio nel profilo pubblico (storia #160)")
class ReviewScreensTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO = new City("Cassino", "FR", new BigDecimal("41.492000"),
            new BigDecimal("13.831000"));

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

    // ============================================== «Recensisci» (criterion 2)

    @Test
    @DisplayName("criterio 2: in «Richieste inviate» «Recensisci» è attivo solo dove canReview dice sì")
    void sentRequestsButtonFollowsCanReview() throws Exception {
        Booking concluded = concluded();
        Booking confirmed = confirmed();
        BookingService bookings = mock(BookingService.class);
        when(bookings.myBookings()).thenReturn(List.of(concluded, confirmed));
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.canReview(concluded)).thenReturn(true);
        MyRequestsController controller = new MyRequestsController(bookings, reviews);
        onFx(() -> Navigator.load(MyRequestsController.FXML_FILE, controller));
        Button review = (Button) ReflectionTestUtils.getField(controller, "reviewButton");

        assertEquals("Recensisci", review.getText());
        assertTrue(review.isDisable(), "no row selected yet");
        assertFalse(onFx(() -> select(controller, concluded, review)), "«Conclusa»");
        assertTrue(onFx(() -> select(controller, confirmed, review)), "still «Confermata»");
    }

    @Test
    @DisplayName("criterio 2: in «Richieste ricevute» il proprietario ha lo stesso pulsante")
    void receivedRequestsButtonFollowsCanReview() throws Exception {
        Booking concluded = concluded();
        Booking confirmed = confirmed();
        BookingService bookings = mock(BookingService.class);
        when(bookings.receivedRequests()).thenReturn(List.of(concluded, confirmed));
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.canReview(concluded)).thenReturn(true);
        ReceivedRequestsController controller = new ReceivedRequestsController(bookings, reviews);
        onFx(() -> Navigator.load(ReceivedRequestsController.FXML_FILE, controller));
        Button review = (Button) ReflectionTestUtils.getField(controller, "reviewButton");

        assertEquals("Recensisci", review.getText());
        assertTrue(review.isDisable(), "no row selected yet");
        assertFalse(onFx(() -> select(controller, concluded, review)), "«Conclusa»");
        assertTrue(onFx(() -> select(controller, confirmed, review)), "still «Confermata»");
    }

    // ============================================== the review window (criteria 3 to 7, 10)

    @Test
    @DisplayName("il titolo dice chi si recensisce: il proprietario per il noleggiatore, e viceversa")
    void titleNamesTheOtherSide() {
        Booking rental = concluded();

        assertEquals("Recensisci il proprietario Chiara Romano", ReviewController.title(rental, true));
        assertEquals("Recensisci il noleggiatore Laura Bianchi", ReviewController.title(rental, false));
    }

    @Test
    @DisplayName("criterio 3: cinque stelle; la quarta premuta → voto 4 e «★★★★☆»; ripremuta → nessun voto")
    void fiveStars() throws Exception {
        ReviewController controller = window(mock(ReviewService.class));
        List<ToggleButton> stars = stars(controller);

        assertEquals(5, stars.size());
        assertNull(controller.rating(), "no star at the opening");
        assertEquals("☆☆☆☆☆", onFx(() -> texts(stars)));

        onFx(() -> {
            stars.get(3).fire();
            return null;
        });
        assertEquals(4, controller.rating());
        assertEquals("★★★★☆", onFx(() -> texts(stars)));

        // Pressing the same star again leaves no star: the rating is missing.
        onFx(() -> {
            stars.get(3).fire();
            return null;
        });
        assertNull(controller.rating());
        assertEquals("☆☆☆☆☆", onFx(() -> texts(stars)));
    }

    @Test
    @DisplayName("criteri 4 e 10: nessuna stella → il servizio riceve null, «Scegli un voto da 1 a 5» in rosso")
    void noRating() throws Exception {
        ReviewService service = mock(ReviewService.class);
        when(service.review(any(), isNull(), any())).thenThrow(new ReviewException(ReviewService.CHOOSE_RATING));
        ReviewController controller = window(service);

        assertFalse(onFx(controller::publish));

        assertShown(label(controller, "formError"), "Scegli un voto da 1 a 5");
        assertFalse(label(controller, "doneLabel").isVisible(), "no «Recensione pubblicata»");
    }

    @Test
    @DisplayName("criterio 5: oltre 500 caratteri il contatore diventa rosso e compare il messaggio del servizio")
    void commentTooLong() throws Exception {
        ReviewService service = mock(ReviewService.class);
        when(service.review(any(), any(), anyString())).thenThrow(new ReviewException(ReviewService.COMMENT_TOO_LONG));
        ReviewController controller = window(service);
        TextArea comment = (TextArea) ReflectionTestUtils.getField(controller, "commentArea");
        Label counter = label(controller, "counterLabel");

        assertEquals("0/500", counter.getText());
        onFx(() -> {
            stars(controller).get(4).fire();
            comment.setText("a".repeat(501));
            return null;
        });
        assertEquals("501/500", counter.getText());
        assertTrue(counter.getStyleClass().contains("testo-errore"));

        assertFalse(onFx(controller::publish));
        assertShown(label(controller, "formError"), "Il commento supera i 500 caratteri");
    }

    @Test
    @DisplayName("criteri 6 e 7: i rifiuti del servizio compaiono con il loro testo e la finestra resta usabile")
    void refusals() throws Exception {
        ReviewService service = mock(ReviewService.class);
        when(service.review(any(), any(), any()))
                .thenThrow(new ReviewException(ReviewService.ALREADY_REVIEWED))
                .thenThrow(new ReviewException(ReviewService.NOT_CONCLUDED));
        ReviewController controller = window(service);
        onFx(() -> {
            stars(controller).get(2).fire();
            return null;
        });

        assertFalse(onFx(controller::publish));
        assertShown(label(controller, "formError"), "Hai già recensito questo noleggio");
        assertFalse(onFx(controller::publish));
        assertShown(label(controller, "formError"), "Puoi recensire solo un noleggio concluso");
        assertFalse(((Button) ReflectionTestUtils.getField(controller, "publishButton")).isDisable());
    }

    @Test
    @DisplayName("criterio 10: «Recensione pubblicata» solo dopo il salvataggio, poi il modulo si blocca")
    void published() throws Exception {
        ReviewService service = mock(ReviewService.class);
        ReviewController controller = window(service);
        onFx(() -> {
            stars(controller).get(4).fire();
            ((TextArea) ReflectionTestUtils.getField(controller, "commentArea")).setText("Tutto perfetto");
            return null;
        });

        assertTrue(onFx(controller::publish));

        verify(service).review(any(Booking.class), eq(5), eq("Tutto perfetto"));
        assertShown(label(controller, "doneLabel"), "Recensione pubblicata");
        assertFalse(label(controller, "formError").isVisible());
        assertTrue(((Button) ReflectionTestUtils.getField(controller, "publishButton")).isDisable());
        assertTrue(((TextArea) ReflectionTestUtils.getField(controller, "commentArea")).isDisable());
        for (ToggleButton star : stars(controller)) {
            assertTrue(star.isDisable());
        }
    }

    @Test
    @DisplayName("criterio 10: salvataggio fallito → messaggio d'errore, nessun «Recensione pubblicata»")
    void saveFailed() throws Exception {
        ReviewService service = mock(ReviewService.class);
        when(service.review(any(), any(), any())).thenThrow(new DatabaseUnavailableException(new RuntimeException()));
        ReviewController controller = window(service);
        onFx(() -> {
            stars(controller).get(4).fire();
            return null;
        });

        assertFalse(onFx(controller::publish));

        assertShown(label(controller, "formError"), DatabaseUnavailableException.MESSAGE);
        assertFalse(label(controller, "doneLabel").isVisible());
        assertFalse(((Button) ReflectionTestUtils.getField(controller, "publishButton")).isDisable());
    }

    // ============================================== public profile (criteria 8 and 9)

    @Test
    @DisplayName("criterio 8: «4,5 ★ (12 recensioni)» e le recensioni nell'ordine del servizio, dalla più recente")
    void averageAndList() throws Exception {
        Booking rental = concluded();
        User chiara = rental.getItem().getOwner();
        User laura = rental.getRenter();
        Review newest = new Review(rental, laura, chiara, 5, "Gentilissima", LocalDateTime.of(2026, 12, 15, 9, 0));
        Review older = new Review(rental, laura, chiara, 4, null, LocalDateTime.of(2026, 12, 1, 18, 0));
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.ratingLineOf(chiara)).thenReturn("4,5 ★ (12 recensioni)");
        when(reviews.reviewsOf(chiara)).thenReturn(List.of(newest, older));
        PublicProfileController controller = profile(chiara, reviews);

        assertEquals("4,5 ★ (12 recensioni)", label(controller, "ratingLabel").getText());
        VBox list = (VBox) ReflectionTestUtils.getField(controller, "reviewList");
        assertTrue(list.isVisible());
        assertEquals(2, list.getChildren().size());
        assertEquals(List.of("★★★★★ · Laura Bianchi · 15/12/2026", "Gentilissima"), texts(list.getChildren().get(0)));
        // No comment: only the first line.
        assertEquals(List.of("★★★★☆ · Laura Bianchi · 01/12/2026"), texts(list.getChildren().get(1)));
    }

    @Test
    @DisplayName("criterio 9: nessuna recensione → «Nessuna recensione» e nessun riquadro")
    void noReviews() throws Exception {
        User chiara = concluded().getItem().getOwner();
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.ratingLineOf(chiara)).thenReturn(ReviewService.NO_REVIEWS);
        when(reviews.reviewsOf(chiara)).thenReturn(List.of());
        PublicProfileController controller = profile(chiara, reviews);

        assertEquals("Nessuna recensione", label(controller, "ratingLabel").getText());
        VBox list = (VBox) ReflectionTestUtils.getField(controller, "reviewList");
        assertFalse(list.isVisible());
        assertTrue(list.getChildren().isEmpty());
    }

    @Test
    @DisplayName("database non raggiungibile: il messaggio solito nella sezione «Recensioni»")
    void databaseDown() throws Exception {
        User chiara = concluded().getItem().getOwner();
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.ratingLineOf(chiara)).thenThrow(new DatabaseUnavailableException(new RuntimeException()));
        PublicProfileController controller = profile(chiara, reviews);

        assertShown(label(controller, "reviewError"), DatabaseUnavailableException.MESSAGE);
        assertEquals("", label(controller, "ratingLabel").getText());
    }

    @Test
    @DisplayName("le stelle di una recensione: piene prima, vuote dopo")
    void starsText() {
        assertEquals("★☆☆☆☆", PublicProfileController.stars(1));
        assertEquals("★★★☆☆", PublicProfileController.stars(3));
        assertEquals("★★★★★", PublicProfileController.stars(5));
    }

    // =================================================================== helpers

    /** Laura rents Chiara's karaoke for 3 days at 20,00 € a day, 150,00 € of deposit. */
    private static Booking confirmed() {
        User chiara = new User("Chiara", "Romano", "chiara@example.com", "hash", CASSINO);
        User laura = new User("Laura", "Bianchi", "laura@example.com", "hash", CASSINO);
        Item karaoke = new Item("Karaoke completo con schermo", "Impianto karaoke", new BigDecimal("20.00"),
                new BigDecimal("150.00"), chiara, new Category("Feste ed eventi"), CASSINO);
        LocalDate start = LocalDate.of(2026, 12, 1);
        Booking booking = new Booking(karaoke, laura, start, start.plusDays(2));
        booking.confirm();
        return booking;
    }

    /** Paid and with the end confirmed by both sides: «Conclusa», as BookingService does (task #203). */
    private static Booking concluded() {
        Booking booking = confirmed();
        ReflectionTestUtils.setField(booking, "paidAt", LocalDateTime.of(2026, 11, 28, 16, 30));
        booking.confirmEndByOwner(LocalDate.of(2026, 12, 4));
        booking.confirmEndByRenter(LocalDate.of(2026, 12, 4));
        return booking;
    }

    private static ReviewController window(ReviewService service) throws Exception {
        ReviewController controller = new ReviewController(service, concluded(), true);
        onFx(() -> Navigator.load(ReviewController.FXML_FILE, controller));
        return controller;
    }

    private static PublicProfileController profile(User user, ReviewService reviews) throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.activeListingsOf(user)).thenReturn(List.of());
        SearchService search = mock(SearchService.class);
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        PublicProfileController controller = new PublicProfileController(user, listings, search, reviews);
        onFx(() -> Navigator.load(PublicProfileController.FXML_FILE, controller));
        return controller;
    }

    @SuppressWarnings("unchecked")
    private static boolean select(Object controller, Booking row, Button button) {
        ((TableView<Booking>) ReflectionTestUtils.getField(controller, "requestTable")).getSelectionModel().select(row);
        return button.isDisable();
    }

    private static List<ToggleButton> stars(ReviewController controller) {
        List<ToggleButton> stars = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            stars.add((ToggleButton) ReflectionTestUtils.getField(controller, "star" + i));
        }
        return stars;
    }

    private static String texts(List<ToggleButton> stars) {
        StringBuilder text = new StringBuilder();
        for (ToggleButton star : stars) {
            text.append(star.getText());
        }
        return text.toString();
    }

    /** The texts of the labels inside one box of the list of reviews. */
    private static List<String> texts(Node box) {
        List<String> texts = new ArrayList<>();
        for (Node child : ((VBox) box).getChildren()) {
            texts.add(((Label) child).getText());
        }
        return texts;
    }

    private static Label label(Object controller, String field) {
        return (Label) ReflectionTestUtils.getField(controller, field);
    }

    private static void assertShown(Label label, String text) {
        assertTrue(label.isVisible(), "not shown: " + text);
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
}
