package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.ListingService;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;

/**
 * The button «Elimina» of the tab «I miei annunci» (task #182, user story
 * #159, criteria 1 and 6).
 *
 * <p>The screen is loaded from profilo.fxml as the app does, with JavaFX
 * started by Monocle headless (no window). ListingService is a Mockito stub:
 * the rules of the deletion are already tested in ListingDeletionH2Test (task
 * #181). {@link Forms#confirm} is replaced by a fixed answer, because
 * showAndWait() would wait for a click that never comes; everything else in
 * Forms is the real code.
 */
@DisplayName("«Elimina» in «I miei annunci» (task #182)")
class DeleteListingScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private final Item drill = item(1L, "Trapano");
    private final Item ladder = item(2L, "Scala");

    private ListingService listings;
    private ProfileController controller;

    /** How many times the main window has been told to read its list again. */
    private final AtomicInteger mainListRefreshes = new AtomicInteger();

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

    @BeforeEach
    void openTheProfile() throws Exception {
        listings = mock(ListingService.class);
        when(listings.myListings()).thenReturn(List.of(drill, ladder));
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(drill.getOwner()));
        controller = new ProfileController(auth, listings);
        controller.setOnListingDeleted(() -> mainListRefreshes.incrementAndGet());
        onFx(() -> {
            Scene scene = new Scene(Navigator.load(ProfileController.FXML_FILE, controller));
            // As when the window is drawn: only now does the TabPane put the
            // content of the tab in the scene, where onDelete() looks for the window.
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return scene;
        });
    }

    @Test
    @DisplayName("criterion 1: «Elimina» is enabled only with a listing selected")
    void buttonFollowsTheSelection() throws Exception {
        Button delete = field("deleteButton");

        assertEquals("Elimina", delete.getText());
        assertTrue(delete.isDisable());
        onFx(() -> {
            table().getSelectionModel().select(drill);
            return null;
        });
        assertFalse(delete.isDisable());
    }

    @Test
    @DisplayName("criterion 1: «Eliminare l'annuncio «titolo»? L'operazione non si può annullare.»")
    void confirmationText() throws Exception {
        assertEquals("Eliminare l'annuncio «Trapano»? L'operazione non si può annullare.",
                clickDelete(drill, false));
    }

    @Test
    @DisplayName("confirmation refused: the service is not called and no message appears")
    void cancelled() throws Exception {
        clickDelete(drill, false);

        verify(listings, never()).delete(any());
        assertEquals(0, mainListRefreshes.get());
        assertEquals(List.of(drill, ladder), table().getItems());
        assertFalse(doneLabel().isVisible());
        assertFalse(formError().isVisible());
    }

    @Test
    @DisplayName("criterion 6: «Annuncio eliminato» only after the answer of the service, and the row goes away")
    void deleted() throws Exception {
        when(listings.delete(drill)).thenAnswer(call -> {
            // Still saving: the confirmation must not be on the screen yet.
            assertFalse(doneLabel().isVisible());
            when(listings.myListings()).thenReturn(List.of(ladder));
            return drill;
        });

        clickDelete(drill, true);

        verify(listings).delete(drill);
        assertTrue(doneLabel().isVisible());
        assertEquals("Annuncio eliminato", doneLabel().getText());
        assertFalse(formError().isVisible());
        assertEquals(List.of(ladder), table().getItems());
        assertEquals(1, mainListRefreshes.get());
    }

    @Test
    @DisplayName("refused by the service: the text of the exception, the listing stays in the table")
    void refused() throws Exception {
        when(listings.delete(drill)).thenThrow(new ListingException(ListingService.CONFIRMED_RENTALS));

        clickDelete(drill, true);

        assertNotDeleted("Non puoi eliminare un annuncio con noleggi confermati");
    }

    @Test
    @DisplayName("criterion 6: the save fails → the usual message, the listing stays as it was")
    void databaseDown() throws Exception {
        when(listings.delete(drill))
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));

        clickDelete(drill, true);

        assertNotDeleted(DatabaseUnavailableException.MESSAGE);
    }

    @Test
    @DisplayName("an error after a deletion replaces «Annuncio eliminato», and the other way round")
    void oneMessageAtATime() throws Exception {
        when(listings.delete(drill)).thenReturn(drill);
        when(listings.delete(ladder)).thenThrow(new ListingException(ListingService.CONFIRMED_RENTALS));

        clickDelete(drill, true);
        clickDelete(ladder, true);
        assertFalse(doneLabel().isVisible());
        assertTrue(formError().isVisible());

        clickDelete(drill, true);
        assertTrue(doneLabel().isVisible());
        assertFalse(formError().isVisible());
    }

    @Test
    @DisplayName("the confirmation looks like the other windows: no icon, «primario» to confirm, «secondario» to cancel")
    void confirmationStyle() throws Exception {
        Alert alert = onFx(() -> {
            Alert built = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.OK, ButtonType.CANCEL);
            Forms.applyStyle(built);
            return built;
        });

        assertNull(alert.getGraphic());
        assertTrue(alert.getDialogPane().lookupButton(ButtonType.OK).getStyleClass().contains("primario"));
        assertTrue(alert.getDialogPane().lookupButton(ButtonType.CANCEL).getStyleClass().contains("secondario"));
    }

    // =================================================================== helpers

    private void assertNotDeleted(String message) throws Exception {
        assertTrue(formError().isVisible());
        assertEquals(message, formError().getText());
        assertFalse(doneLabel().isVisible());
        assertEquals(List.of(drill, ladder), table().getItems());
        verify(listings, times(1)).myListings();
        assertEquals(0, mainListRefreshes.get());
    }

    /**
     * Selects the row and clicks «Elimina», answering OK or Cancel to the
     * confirmation. The static mock works only on the thread that creates it,
     * so it is created on the JavaFX thread, the one that runs onDelete().
     *
     * @return the text of the confirmation, as the user reads it
     */
    private String clickDelete(Item item, boolean answer) throws Exception {
        return onFx(() -> {
            StringBuilder question = new StringBuilder();
            // Given as the default answer and not with when(...): stubbing a method
            // that calls the real code would open the window while stubbing it.
            try (MockedStatic<Forms> forms = mockStatic(Forms.class, call -> {
                if (!call.getMethod().getName().equals("confirm")) {
                    return call.callRealMethod();
                }
                question.append(call.<String>getArgument(1)).append(' ').append(call.<String>getArgument(2));
                return answer;
            })) {
                table().getSelectionModel().select(item);
                this.<Button>field("deleteButton").fire();
            }
            return question.toString();
        });
    }

    private TableView<Item> table() {
        return field("listingTable");
    }

    private Label doneLabel() {
        return field("doneLabel");
    }

    private Label formError() {
        return field("formError");
    }

    @SuppressWarnings("unchecked")
    private <T> T field(String name) {
        return (T) ReflectionTestUtils.getField(controller, name);
    }

    private static Item item(long id, String title) {
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User mario = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), cassino);
        Item item = new Item(title, null, new BigDecimal("8.50"), new BigDecimal("20.00"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(item, "id", id);
        ReflectionTestUtils.setField(item, "publishedAt", LocalDateTime.of(2026, 12, 1, 10, 0));
        return item;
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
}
