package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.application.Platform;
import javafx.scene.Parent;

/**
 * Navigator.load must work even when the thread has no context class loader.
 *
 * <p>On macOS, after AWT has started (photo thumbnails while publishing a
 * listing), JavaFX runs the clicks on the «AppKit Thread», whose context class
 * loader is null; opening the details of a listing then failed with
 * «Could not load scheda.fxml». Here the same situation is recreated on the
 * JavaFX thread of the tests (Monocle headless, no window).
 */
@DisplayName("Navigator.load with no context class loader (macOS «AppKit Thread»)")
class NavigatorClassLoaderTest {

    private static final long TIMEOUT_SECONDS = 10;

    @BeforeAll
    static void startJavaFx() throws Exception {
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
        // As in the app: the first screens (login, list) are loaded normally,
        // before AWT starts, so FXMLLoader is already initialized.
        CompletableFuture<Object> warmUp = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                warmUp.complete(new javafx.fxml.FXMLLoader());
            } catch (Throwable failure) {
                warmUp.completeExceptionally(failure);
            }
        });
        assertNotNull(warmUp.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("the details page loads although the thread has no context class loader")
    void detailsPage() throws Exception {
        Item item = item();
        Parent page = withoutContextClassLoader(() -> Navigator.load(ItemDetailController.FXML_FILE,
                new ItemDetailController(item, List.of())));

        assertNotNull(page);
    }

    /** Runs the code on the JavaFX thread with a null context class loader, then puts the old one back. */
    private static <T> T withoutContextClassLoader(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            Thread thread = Thread.currentThread();
            ClassLoader before = thread.getContextClassLoader();
            thread.setContextClassLoader(null);
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            } finally {
                thread.setContextClassLoader(before);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static Item item() {
        City genova = new City("Genova", "GE", new BigDecimal("44.405000"), new BigDecimal("8.946000"));
        User owner = new User("Chiara", "Romano", "chiara@example.com", "hash", genova);
        ReflectionTestUtils.setField(owner, "id", 7L);
        Item item = new Item("Arco di palloncini con struttura", "Arco per feste", new BigDecimal("6.00"),
                new BigDecimal("30.00"), owner, new Category("Feste ed eventi"), genova);
        ReflectionTestUtils.setField(item, "id", 12L);
        return item;
    }
}
