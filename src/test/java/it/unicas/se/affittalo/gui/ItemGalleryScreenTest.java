package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;

@DisplayName("Photo gallery in the details of a listing (task #139, user story #128 criterion 10)")
class ItemGalleryScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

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

    @Test
    @DisplayName("three photos are shown one at a time, from the cover, with «‹» and «›»")
    void threePhotosInOrder() throws Exception {
        ItemDetailController controller = load(List.of(png(30), png(40), png(50)));

        assertEquals(30, shownWidth(controller));
        assertEquals("1 di 3", label(controller, "positionLabel").getText());
        assertTrue(button(controller, "previousButton").isDisable());

        click(controller, "onNext");
        assertEquals(40, shownWidth(controller));
        assertEquals("2 di 3", label(controller, "positionLabel").getText());

        click(controller, "onNext");
        assertEquals(50, shownWidth(controller));
        assertEquals("3 di 3", label(controller, "positionLabel").getText());
        assertTrue(button(controller, "nextButton").isDisable());

        click(controller, "onPrevious");
        assertEquals(40, shownWidth(controller));
        assertFalse(button(controller, "nextButton").isDisable());
    }

    @Test
    @DisplayName("the buttons show «‹» and «›»")
    void arrows() throws Exception {
        ItemDetailController controller = load(List.of(png(30), png(40)));

        assertEquals("‹", button(controller, "previousButton").getText());
        assertEquals("›", button(controller, "nextButton").getText());
        assertTrue(button(controller, "previousButton").isVisible());
        assertTrue(button(controller, "nextButton").isVisible());
    }

    @Test
    @DisplayName("with a single photo the buttons are hidden")
    void singlePhoto() throws Exception {
        ItemDetailController controller = load(List.of(png(30)));

        assertEquals(30, shownWidth(controller));
        assertFalse(button(controller, "previousButton").isVisible());
        assertFalse(button(controller, "nextButton").isVisible());
        assertFalse(label(controller, "positionLabel").isVisible());
    }

    @Test
    @DisplayName("a listing without photos shows segnaposto.png and no buttons")
    void noPhotos() throws Exception {
        ItemDetailController controller = load(List.of());

        assertNotNull(image(controller).getImage());
        assertTrue(image(controller).getImage().getWidth() > 0);
        assertFalse(button(controller, "previousButton").isVisible());
        assertFalse(button(controller, "nextButton").isVisible());
    }

    @Test
    @DisplayName("the photo keeps its proportions")
    void preserveRatio() throws Exception {
        ItemDetailController controller = load(List.of(png(30)));

        assertTrue(image(controller).isPreserveRatio());
    }

    @Test
    @DisplayName("the position is written as «1 di 3»")
    void position() {
        assertEquals("1 di 3", ItemDetailController.describePosition(0, 3));
        assertEquals("3 di 3", ItemDetailController.describePosition(2, 3));
    }

    private static ItemDetailController load(List<byte[]> photos) throws Exception {
        ItemDetailController controller = new ItemDetailController(drill(), photos);
        onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));
        return controller;
    }

    private static void click(ItemDetailController controller, String handler) throws Exception {
        Method method = ItemDetailController.class.getDeclaredMethod(handler);
        method.setAccessible(true);
        onFx(() -> method.invoke(controller));
    }

    private static double shownWidth(ItemDetailController controller) throws Exception {
        return image(controller).getImage().getWidth();
    }

    private static ImageView image(ItemDetailController controller) throws Exception {
        return field(controller, "galleryImage", ImageView.class);
    }

    private static Button button(ItemDetailController controller, String fxId) throws Exception {
        return field(controller, fxId, Button.class);
    }

    private static Label label(ItemDetailController controller, String fxId) throws Exception {
        return field(controller, fxId, Label.class);
    }

    private static Item drill() {
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User owner = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), cassino);
        Item drill = new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20.00"), owner,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 1L);
        return drill;
    }

    private static byte[] png(int width) throws Exception {
        BufferedImage image = new BufferedImage(width, 20, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out), "no PNG writer available");
        return out.toByteArray();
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

    private static <T> T field(Object owner, String name, Class<T> type) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(owner));
    }
}
