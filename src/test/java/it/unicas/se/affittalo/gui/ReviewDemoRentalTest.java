package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;
import it.unicas.se.affittalo.repository.UserRepository;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CaricatoreDatiDemo;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;

/**
 * The «Finito quando» of task #209 (user story #160): after a concluded demo
 * rental the two sides review each other and the rating appears in the
 * public profile.
 *
 * <p>Everything is real except the listings of the profile: the demo data on
 * H2, {@link ReviewService}, the review window loaded from recensione.fxml
 * and the public profile loaded from profilo-pubblico.fxml, with JavaFX
 * headless (Monocle). The windows run on the JavaFX thread, as in the app,
 * so the transaction of the test is off (as in ReviewRulesH2Test): what the
 * service saves is committed, and {@link #emptyDatabase()} deletes it.
 */
@DataJpaTest
@Import({ CaricatoreDatiDemo.class, ReviewService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#209 Noleggio demo concluso: le due parti si recensiscono e il voto compare nel profilo")
class ReviewDemoRentalTest {

    private static final long TIMEOUT_SECONDS = 10;

    /** A fixed moment for the demo data, so the dates do not depend on today. */
    private static final LocalDateTime NOW = LocalDate.of(2027, 3, 1).atTime(10, 30);

    /** A «Conclusa» rental of prenotazioni.csv (task #168). */
    private static final String DEMO_ITEM = "E-reader Kindle Paperwhite";

    @Autowired private CaricatoreDatiDemo loader;
    @Autowired private ReviewService reviewService;
    @Autowired private AuthService auth;
    @Autowired private ReviewRepository reviews;
    @Autowired private MessageRepository messages;
    @Autowired private BookingRepository bookings;
    @Autowired private ItemPhotoRepository photos;
    @Autowired private AvailabilityRepository availabilities;
    @Autowired private ItemRepository items;
    @Autowired private UserRepository users;
    @Autowired private CategoryRepository categories;
    @Autowired private CityRepository cities;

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

    /**
     * Spring may already have run the loader at startup, and other test
     * classes may have left data: every test starts from an empty database
     * and leaves it empty. Reviews and messages first, they point to the
     * bookings and to the users (foreign keys).
     */
    @BeforeEach
    @AfterEach
    void emptyDatabase() {
        auth.logout();
        reviews.deleteAllInBatch();
        messages.deleteAllInBatch();
        bookings.deleteAllInBatch();
        photos.deleteAllInBatch();
        availabilities.deleteAllInBatch();
        items.deleteAllInBatch();
        users.deleteAllInBatch();
        categories.deleteAllInBatch();
        cities.deleteAllInBatch();
    }

    @Test
    @DisplayName("il noleggiatore e il proprietario si recensiscono, poi i profili mostrano voto e recensione")
    void bothSidesReviewAndTheRatingAppears() throws Exception {
        loader.load(NOW);
        Booking rental = concludedDemoRental();
        User renter = rental.getRenter();
        User owner = rental.getItem().getOwner();
        //Recensioni già presenti nei dati dimostrativi
        long demoReviews = reviews.count();

        // The renter, from «Richieste inviate»: 5 stars and a comment.
        auth.signIn(renter);
        assertTrue(reviewService.canReview(rental), "«Recensisci» active for the renter");
        ReviewController renterWindow = window(rental, true);
        assertTrue(onFx(() -> publish(renterWindow, 5, "Kindle come nuovo, consegna puntuale")));
        assertShown(label(renterWindow, "doneLabel"), "Recensione pubblicata");

        // The owner, from «Richieste ricevute»: 4 stars, no comment.
        auth.signIn(owner);
        assertTrue(reviewService.canReview(rental), "«Recensisci» active for the owner");
        ReviewController ownerWindow = window(rental, false);
        assertTrue(onFx(() -> publish(ownerWindow, 4, "")));
        assertShown(label(ownerWindow, "doneLabel"), "Recensione pubblicata");

        assertEquals(demoReviews + 2, reviews.count());

        // The public profile of the owner: the renter's review.
        PublicProfileController ownerProfile = profile(owner);
        assertEquals("5,0 ★ (1 recensione)", label(ownerProfile, "ratingLabel").getText());
        VBox ownerList = (VBox) ReflectionTestUtils.getField(ownerProfile, "reviewList");
        assertEquals(1, ownerList.getChildren().size());
        Label first = (Label) ((VBox) ownerList.getChildren().get(0)).getChildren().get(0);
        assertTrue(first.getText().startsWith("★★★★★ · " + PublicProfileController.fullName(renter)), first.getText());

        // The public profile of the renter: the owner's review.
        PublicProfileController renterProfile = profile(renter);
        assertEquals("4,0 ★ (1 recensione)", label(renterProfile, "ratingLabel").getText());
    }

    @Test
    @DisplayName("la stessa parte non recensisce due volte: la seconda volta «Hai già recensito questo noleggio»")
    void secondReviewRefused() throws Exception {
        loader.load(NOW);
        Booking rental = concludedDemoRental();
        //Recensioni già presenti nei dati dimostrativi
        long demoReviews = reviews.count();
        auth.signIn(rental.getRenter());

        ReviewController first = window(rental, true);
        assertTrue(onFx(() -> publish(first, 5, null)));
        ReviewController second = window(rental, true);
        assertFalse(onFx(() -> publish(second, 3, null)));

        assertShown(label(second, "formError"), "Hai già recensito questo noleggio");
        assertEquals(demoReviews + 1, reviews.count());
    }

    // =================================================================== helpers

    private Booking concludedDemoRental() {
        List<Booking> concluded = bookings.findAll().stream()
                .filter(booking -> booking.getStatus() == BookingStatus.COMPLETED)
                .filter(booking -> DEMO_ITEM.equals(booking.getItem().getTitle()))
                .toList();
        assertEquals(1, concluded.size(), "the demo data has one concluded rental of the " + DEMO_ITEM);
        return concluded.get(0);
    }

    private ReviewController window(Booking rental, boolean authorIsRenter) throws Exception {
        ReviewController controller = new ReviewController(reviewService, rental, authorIsRenter);
        onFx(() -> Navigator.load(ReviewController.FXML_FILE, controller));
        return controller;
    }

    /** What the user does: presses the star of the rating, writes the comment, presses «Pubblica». */
    private static boolean publish(ReviewController controller, int rating, String comment) {
        ((ToggleButton) ReflectionTestUtils.getField(controller, "star" + rating)).fire();
        ((TextArea) ReflectionTestUtils.getField(controller, "commentArea")).setText(comment);
        return controller.publish();
    }

    private PublicProfileController profile(User user) throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.activeListingsOf(user)).thenReturn(List.of());
        SearchService search = mock(SearchService.class);
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        PublicProfileController controller = new PublicProfileController(user, listings, search, reviewService);
        onFx(() -> Navigator.load(PublicProfileController.FXML_FILE, controller));
        return controller;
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
