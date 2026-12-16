package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.PublishRequest;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

@DisplayName("Photos in the publish form (task #138, user story #128)")
class PublishPhotosScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    @TempDir
    Path folder;

    private ListingService listings;
    private PublishController controller;

    @BeforeAll
    static void startJavaFxWithoutWindows() throws InterruptedException {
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

    @BeforeEach
    void loadForm() throws Exception {
        listings = mock(ListingService.class);
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        controller = new PublishController(listings, catalog, () -> { });
        onFx(() -> Navigator.load("pubblica.fxml", controller));
    }

    @Test
    @DisplayName("criterion 1: the «Aggiungi foto» button opens the choice of JPG and PNG files")
    void addPhotosButton() throws Exception {
        assertEquals("Aggiungi foto", button("addPhotoButton").getText());
        assertEquals(List.of("*.jpg", "*.jpeg", "*.png"), PublishController.EXTENSIONS);
        assertFalse(button("addPhotoButton").isDisable());
    }

    @Test
    @DisplayName("criterion 5: the previews follow the order of choice and the first is the cover")
    void previewsInOrder() throws Exception {
        List<Path> chosen = pngs(3);

        onFx(() -> { controller.addChosen(chosen); return null; });

        assertEquals(chosen, controller.chosenPhotos());
        assertEquals(3, previews().getChildren().size());
        assertEquals("Copertina", caption(0));
        assertEquals("", caption(1));
        assertEquals("", caption(2));
    }

    @Test
    @DisplayName("criterion 6: «Rimuovi» under a preview takes that photo away")
    void removePhoto() throws Exception {
        List<Path> chosen = pngs(3);
        onFx(() -> { controller.addChosen(chosen); return null; });

        onFx(() -> { removeButton(0).fire(); return null; });

        assertEquals(List.of(chosen.get(1), chosen.get(2)), controller.chosenPhotos());
        assertEquals(2, previews().getChildren().size());
        assertEquals("Copertina", caption(0));
    }

    @Test
    @DisplayName("criteria 8 and 9: only the first photos up to 5 are added, with the message, and the button is disabled")
    void atMostFive() throws Exception {
        List<Path> chosen = pngs(7);

        onFx(() -> { controller.addChosen(chosen); return null; });

        assertEquals(chosen.subList(0, 5), controller.chosenPhotos());
        assertEquals(5, previews().getChildren().size());
        assertTrue(label("photoError").isVisible());
        assertEquals("Puoi aggiungere al massimo 5 foto", label("photoError").getText());
        assertTrue(button("addPhotoButton").isDisable());

        onFx(() -> { removeButton(4).fire(); return null; });
        assertFalse(button("addPhotoButton").isDisable());
    }

    @Test
    @DisplayName("the chosen files go to the service, which answers with its message")
    void photosGoToTheService() throws Exception {
        List<Path> chosen = pngs(2);
        when(listings.publish(any())).thenThrow(
                new InvalidListingDataException(InvalidListingDataException.Field.PHOTOS, "Impossibile leggere la foto"));
        onFx(() -> { controller.addChosen(chosen); return null; });

        onFx(() -> { publish(); return null; });

        ArgumentCaptor<PublishRequest> request = ArgumentCaptor.forClass(PublishRequest.class);
        verify(listings).publish(request.capture());
        assertEquals(chosen, request.getValue().photos());
        assertTrue(label("photoError").isVisible());
        assertEquals("Impossibile leggere la foto", label("photoError").getText());
    }

    private void publish() throws Exception {
        Method onPublish = PublishController.class.getDeclaredMethod("onPublish");
        onPublish.setAccessible(true);
        onPublish.invoke(controller);
    }

    private HBox previews() throws Exception {
        return field("photoBox", HBox.class);
    }

    private String caption(int index) throws Exception {
        return ((Label) ((VBox) previews().getChildren().get(index)).getChildren().get(1)).getText();
    }

    private Button removeButton(int index) throws Exception {
        return (Button) ((VBox) previews().getChildren().get(index)).getChildren().get(2);
    }

    private Button button(String fxId) throws Exception {
        return field(fxId, Button.class);
    }

    private Label label(String fxId) throws Exception {
        return field(fxId, Label.class);
    }

    private <T> T field(String name, Class<T> type) throws Exception {
        Field field = PublishController.class.getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(controller));
    }

    private List<Path> pngs(int count) throws Exception {
        List<Path> files = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Path file = folder.resolve("foto" + i + ".png");
            ImageIO.write(new BufferedImage(20 + i, 20, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
            files.add(file);
        }
        return files;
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
