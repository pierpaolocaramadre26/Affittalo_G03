package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;

/**
 * The details of a listing (task #102, user story #97, criteria 2, 3, 4, 6).
 *
 * <p>scheda.fxml is loaded for real with {@code Navigator.load}, on JavaFX
 * started with Monocle headless as in {@link CardListScreenTest}: no window
 * is opened. The controller receives only the item, no service and no logged
 * user, so the screen works for anyone (criterion 6).
 */
@DisplayName("Details of a listing (task #102)")
class ItemDetailScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final User OWNER =
            new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), CASSINO);

    @BeforeAll
    static void startJavaFxWithoutWindows() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            // Another test class started JavaFX in this JVM: it can only start once.
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Nested
    @DisplayName("scheda.fxml loaded with ItemDetailController")
    class Screen {

        @Test
        @DisplayName("the FXML loads without a logged user and every @FXML field is injected")
        void fxmlLoadsWithTheController() throws Exception {
            ItemDetailController controller = new ItemDetailController(drill("Con valigetta"));

            onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));

            List<String> notInjected = new ArrayList<>();
            for (Field field : ItemDetailController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class)) {
                    field.setAccessible(true);
                    if (field.get(controller) == null) {
                        notInjected.add(field.getName());
                    }
                }
            }
            assertTrue(notInjected.isEmpty(), "fields left null by FXMLLoader: " + notInjected);
        }

        @Test
        @DisplayName("criteria 2 and 3: every field of the listing, amounts in euro with two decimals")
        void showsEveryField() throws Exception {
            ItemDetailController controller = new ItemDetailController(drill("Con valigetta"));
            onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));

            assertEquals("Trapano a percussione", text(controller, "titleLabel"));
            assertEquals("Con valigetta", text(controller, "descriptionLabel"));
            assertEquals("Fai da te", text(controller, "categoryLabel"));
            assertEquals("Cassino (FR)", text(controller, "cityLabel"));
            assertEquals("8,50 € al giorno", text(controller, "priceLabel"));
            assertEquals("20,00 €", text(controller, "depositLabel"));
            assertEquals("Mario Rossi", text(controller, "ownerLabel"));
            assertEquals("01/12/2026", text(controller, "publishedLabel"));
        }

        @Test
        @DisplayName("criterion 4: a listing without description shows «Nessuna descrizione»")
        void noDescription() throws Exception {
            ItemDetailController controller = new ItemDetailController(drill(null));
            onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));

            assertEquals("Nessuna descrizione", text(controller, "descriptionLabel"));
        }

        @Test
        @DisplayName("an empty box is left for the buttons «Disponibilità» and «Richiedi»")
        void roomForTheButtons() throws Exception {
            ItemDetailController controller = new ItemDetailController(drill(null));
            onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));

            HBox actions = field(controller, "actionBox", HBox.class);
            assertTrue(actions.getChildren().isEmpty());
        }
    }

    @Nested
    @DisplayName("formatting")
    class Formatting {

        @Test
        @DisplayName("amounts as in the list: two decimals and «€»")
        void euro() {
            assertEquals("0,00 €", normalise(ItemDetailController.formatEuro(BigDecimal.ZERO)));
            assertEquals("1.250,00 €", normalise(ItemDetailController.formatEuro(new BigDecimal("1250"))));
            assertEquals(ItemCard.formatPricePerDay(new BigDecimal("8.5")),
                    ItemDetailController.formatPricePerDay(new BigDecimal("8.5")));
        }

        @Test
        @DisplayName("null or blank description → «Nessuna descrizione»")
        void description() {
            assertEquals("Nessuna descrizione", ItemDetailController.describe(null));
            assertEquals("Nessuna descrizione", ItemDetailController.describe("   "));
            assertEquals("Usato poco", ItemDetailController.describe("Usato poco"));
        }

        @Test
        @DisplayName("publication date as dd/MM/yyyy")
        void date() {
            assertEquals("05/12/2026", ItemDetailController.formatDate(LocalDateTime.of(2026, 12, 5, 18, 30)));
            assertEquals("", ItemDetailController.formatDate(null));
        }
    }

    private static Item drill(String description) {
        Item drill = new Item("Trapano a percussione", description, new BigDecimal("8.50"),
                new BigDecimal("20.00"), OWNER, DIY, CASSINO);
        ReflectionTestUtils.setField(drill, "id", 1L);
        ReflectionTestUtils.setField(drill, "publishedAt", LocalDateTime.of(2026, 12, 1, 19, 14));
        return drill;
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

    private static String text(Object controller, String fxId) throws Exception {
        return normalise(field(controller, fxId, Labeled.class).getText());
    }

    /** The Italian currency format puts a non-breaking space before "€". */
    private static String normalise(String text) {
        return text.replace(' ', ' ').replace(' ', ' ');
    }

    private static <T> T field(Object owner, String name, Class<T> type) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(owner));
    }
}
