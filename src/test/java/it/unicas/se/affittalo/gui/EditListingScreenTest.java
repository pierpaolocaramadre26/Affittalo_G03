package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.PublishRequest;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * The publish form in edit mode (task #179, user story #158, criteria 1, 4,
 * 5, 7 and 8) and the button «Modifica» of «I miei annunci».
 *
 * <p>As in the other screen tests, JavaFX is started by Monocle headless (no
 * window) and ListingService is a Mockito stub: the rules of the change are
 * already tested in ListingUpdateTest and ListingUpdateH2Test (tasks #177 and
 * #178). Here only the screen is checked.
 */
@DisplayName("Edit a listing from «I miei annunci» (task #179)")
class EditListingScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private final Category tools = withId(new Category("Fai da te"), 1L);
    private final City cassino = withId(new City("Cassino", "FR",
            new BigDecimal("41.492000"), new BigDecimal("13.831000")), 1L);
    private final Item drill = item();

    private ListingService listings;
    private PublishController form;

    /** How many times the form has run afterSave. */
    private final AtomicInteger saves = new AtomicInteger();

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

    /** Opens pubblica.fxml for {@code drill}, as Navigator.openEdit does, in a stage never shown. */
    @BeforeEach
    void openTheForm() throws Exception {
        listings = mock(ListingService.class);
        when(listings.photosOf(any())).thenReturn(List.of(png(), png()));
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of(tools));
        when(catalog.cities()).thenReturn(List.of(cassino));
        form = new PublishController(listings, catalog, drill, () -> saves.incrementAndGet());
        onFx(() -> {
            new Stage().setScene(new Scene(Navigator.load("pubblica.fxml", form)));
            return null;
        });
    }

    @Test
    @DisplayName("criteria 1 and 4: the form shows the data and the photos of the listing, the button is «Salva modifiche»")
    void formFilledWithTheListing() {
        assertEquals("Modifica annuncio", this.<Label>field(form, "pageTitle").getText());
        assertEquals("Salva modifiche", this.<Button>field(form, "publishButton").getText());
        assertEquals("Trapano", this.<TextField>field(form, "titleField").getText());
        assertEquals("Trapano a percussione", this.<TextArea>field(form, "descriptionArea").getText());
        assertSame(tools, this.<ComboBox<Category>>field(form, "categoryBox").getValue());
        assertSame(cassino, this.<ComboBox<City>>field(form, "cityBox").getValue());
        assertEquals("8,50", this.<TextField>field(form, "priceField").getText());
        assertEquals("20,00", this.<TextField>field(form, "depositField").getText());

        // The two saved photos are in the form, in order, the first is the cover.
        assertEquals(2, form.chosenPhotos().size());
        HBox previews = field(form, "photoBox");
        assertEquals(2, previews.getChildren().size());
        assertEquals("Copertina", ((Label) ((VBox) previews.getChildren().get(0)).getChildren().get(1)).getText());
    }

    @Test
    @DisplayName("criterion 7: «Salva modifiche» sends the new data to update, then afterSave runs")
    void saveCallsUpdate() throws Exception {
        onFx(() -> {
            this.<TextField>field(form, "titleField").setText("Trapano nuovo");
            this.<TextField>field(form, "priceField").setText("9,90");
            this.<Button>field(form, "publishButton").fire();
            return null;
        });

        ArgumentCaptor<PublishRequest> request = ArgumentCaptor.forClass(PublishRequest.class);
        verify(listings).update(same(drill), request.capture());
        verify(listings, never()).publish(any());
        assertEquals("Trapano nuovo", request.getValue().title());
        assertEquals(new BigDecimal("9.90"), request.getValue().pricePerDay());
        assertEquals(2, request.getValue().photos().size(), "the photos kept go to the service again");
        assertEquals(1, saves.get());
    }

    @Test
    @DisplayName("criterion 8: the refusal of the service is shown and afterSave does not run")
    void notTheOwner() throws Exception {
        when(listings.update(any(), any())).thenThrow(new ListingException(ListingService.NOT_YOUR_LISTING_TO_EDIT));

        onFx(() -> {
            this.<Button>field(form, "publishButton").fire();
            return null;
        });

        Label error = field(form, "formError");
        assertTrue(error.isVisible());
        assertEquals("Puoi modificare solo i tuoi annunci", error.getText());
        assertEquals(0, saves.get());
    }

    @Test
    @DisplayName("criterion 5: «Annulla» closes the form without calling the service")
    void cancel() throws Exception {
        onFx(() -> {
            ReflectionTestUtils.invokeMethod(form, "onCancel");
            return null;
        });

        verify(listings, never()).update(any(), any());
        assertEquals(0, saves.get());
    }

    @Test
    @DisplayName("criteria 1 and 7: «Modifica» opens the selected listing; after the save the table is read again and «Modifiche salvate» appears")
    void editButtonInTheProfile() throws Exception {
        when(listings.myListings()).thenReturn(List.of(drill));
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(drill.getOwner()));
        ProfileController profile = new ProfileController(auth, listings);
        AtomicReference<Item> opened = new AtomicReference<>();
        // As Navigator.openProfile does, without opening the window: the "form" saves at once.
        profile.setOnEditListing(item -> {
            opened.set(item);
            profile.listingSaved();
        });
        AtomicInteger mainListRefreshes = new AtomicInteger();
        profile.setOnListingDeleted(() -> mainListRefreshes.incrementAndGet());
        onFx(() -> Navigator.load(ProfileController.FXML_FILE, profile));

        Button edit = field(profile, "editButton");
        assertEquals("Modifica", edit.getText());
        assertTrue(edit.isDisable(), "nothing selected yet");

        onFx(() -> {
            this.<TableView<Item>>field(profile, "listingTable").getSelectionModel().select(drill);
            edit.fire();
            return null;
        });

        assertSame(drill, opened.get());
        verify(listings, times(2)).myListings();
        Label done = field(profile, "doneLabel");
        assertTrue(done.isVisible());
        assertEquals("Modifiche salvate", done.getText());
        assertEquals(1, mainListRefreshes.get());
        assertFalse(this.<Label>field(profile, "formError").isVisible());
    }

    private Item item() {
        User mario = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), cassino);
        Item item = new Item("Trapano", "Trapano a percussione", new BigDecimal("8.50"), new BigDecimal("20.00"),
                mario, tools, cassino);
        ReflectionTestUtils.setField(item, "id", 1L);
        ReflectionTestUtils.setField(item, "publishedAt", LocalDateTime.of(2026, 12, 1, 10, 0));
        return item;
    }

    private static <T> T withId(T entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    /** A small real PNG, as the database keeps it. */
    private static byte[] png() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return bytes.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private <T> T field(Object controller, String name) {
        return (T) ReflectionTestUtils.getField(controller, name);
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
