package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/**
 * The list of listings as cards (task #144, user story #141), without opening a window.
 *
 * <p>{@link ItemListScreenTest} reads elenco.fxml as plain XML and never starts
 * JavaFX. That is enough for the names, but not for a card: an
 * {@link ItemCard} is made of {@link Label}s, and a JavaFX control cannot be
 * created before the JavaFX toolkit has started ("Toolkit not initialized").
 *
 * <p>So this class starts the toolkit with <b>Monocle headless</b> (test
 * dependency {@code org.testfx:openjfx-monocle}): JavaFX runs, draws in memory
 * with the software renderer and never opens a window or needs a screen. In
 * this way {@code ./mvnw test} keeps working everywhere, even on a machine
 * with no display (user story #84), and nothing pops up on the developer's
 * desktop.
 *
 * <p>What is checked:
 * <ul>
 *   <li>a card built for a listing with no cover shows the placeholder image
 *       (user story #141, criterion 7);</li>
 *   <li>the card shows title, «8,50 € al giorno» and city (criteria 2 and 3)
 *       and keeps the cover proportions (criterion 4);</li>
 *   <li>elenco.fxml really loads with ItemListController, with the same
 *       {@code Navigator.load} the app uses: a wrong {@code fx:id} or
 *       {@code onAction} would make the loading fail;</li>
 *   <li>with no results the screen still says «Nessun annuncio trovato»
 *       (criterion 6: the filters and the message work as in the table list);</li>
 *   <li>the covers given by {@code SearchService.coverThumbnails} reach the
 *       right cards, with one call for the whole list (task #142).</li>
 * </ul>
 */
@DisplayName("List of listings as cards (task #144)")
class CardListScreenTest {

    /** Maximum wait for something run on the JavaFX thread. */
    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final User OWNER =
            new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), CASSINO);

    /** segnaposto.png, loaded as the controller loads it. */
    private static Image placeholder;

    @BeforeAll
    static void startJavaFxWithoutWindows() throws Exception {
        startHeadlessToolkit();
        placeholder = new Image(
                ItemListController.class.getResource(ItemListController.PLACEHOLDER_IMAGE).toExternalForm());
        assertFalse(placeholder.isError(), "segnaposto.png must be a valid image");
    }

    // ================================================================== the card

    @Nested
    @DisplayName("ItemCard")
    class Card {

        @Test
        @DisplayName("criterion 7: a card built for a listing without cover shows the placeholder")
        void listingWithoutCoverShowsThePlaceholder() throws Exception {
            ItemListController controller = controllerWithPlaceholder();

            // The same private method refresh() uses for every listing:
            // cover = null means "this listing has no photo".
            ItemCard card = onFx(() -> cardOf(controller, drill(), null));

            assertSame(placeholder, coverOf(card).getImage());
        }

        @Test
        @DisplayName("criterion 7: no bytes, empty bytes or bytes that are not an image → placeholder")
        void everyMissingCoverBecomesThePlaceholder() throws Exception {
            assertSame(placeholder, ItemCard.toImage(null, placeholder));
            assertSame(placeholder, ItemCard.toImage(new byte[0], placeholder));
            assertSame(placeholder, onFx(() -> ItemCard.toImage(new byte[] {1, 2, 3}, placeholder)));
        }

        @Test
        @DisplayName("criterion 2: a listing with a real cover shows its cover, not the placeholder")
        void listingWithCoverShowsTheCover() throws Exception {
            byte[] png = pngBytes();
            ItemListController controller = controllerWithPlaceholder();

            ItemCard card = onFx(() -> cardOf(controller, drill(), png));

            Image cover = coverOf(card).getImage();
            assertNotSame(placeholder, cover);
            assertFalse(cover.isError());
        }

        @Test
        @DisplayName("criteria 2 and 3: the card shows title, «8,50 € al giorno» and city")
        void cardTexts() throws Exception {
            ItemCard card = onFx(() -> new ItemCard(drill(), placeholder));

            List<String> texts = labelTexts(card);
            assertTrue(texts.contains("Trapano a percussione"), "title missing: " + texts);
            assertTrue(texts.contains("8,50 € al giorno"), "price missing: " + texts);
            assertTrue(texts.contains("Cassino (FR)"), "city missing: " + texts);
            assertEquals("Trapano a percussione", card.getItem().getTitle());
        }

        @Test
        @DisplayName("criterion 4: the cover fills 220 × 150 and keeps its proportions")
        void coverIsNotDeformed() throws Exception {
            ItemCard card = onFx(() -> new ItemCard(drill(), placeholder));
            ImageView cover = coverOf(card);

            assertTrue(cover.isPreserveRatio(), "the cover must keep its proportions");
            assertEquals(ItemCard.WIDTH, cover.getFitWidth(), 0.0001);
            assertEquals(ItemCard.COVER_HEIGHT, cover.getFitHeight(), 0.0001);
            // The viewport cut from the image has the same ratio as the box: nothing is stretched.
            assertEquals(ItemCard.WIDTH / ItemCard.COVER_HEIGHT,
                    cover.getViewport().getWidth() / cover.getViewport().getHeight(), 0.0001);
            assertTrue(card.getStyleClass().contains(ItemCard.CARD_STYLE));
        }
    }

    // ================================================================ the screen

    @Nested
    @DisplayName("elenco.fxml loaded with ItemListController")
    class Screen {

        @Test
        @DisplayName("the FXML loads and every @FXML field is injected (fx:id and onAction coincide)")
        void fxmlLoadsWithTheController() throws Exception {
            ItemListController controller = controller(List.of());

            onFx(() -> Navigator.load(ItemListController.FXML_FILE, controller));

            List<String> notInjected = new ArrayList<>();
            for (Field field : ItemListController.class.getDeclaredFields()) {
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
        @DisplayName("criterion 6: no results → «Nessun annuncio trovato», unchanged")
        void noResultsMessage() throws Exception {
            ItemListController controller = controller(List.of());
            onFx(() -> Navigator.load(ItemListController.FXML_FILE, controller));

            Label empty = field(controller, "emptyLabel", Label.class);
            Label count = field(controller, "countLabel", Label.class);
            Node scroll = field(controller, "cardScroll", Node.class);

            assertEquals("Nessun annuncio trovato", empty.getText());
            assertTrue(empty.isVisible(), "the message must be shown");
            assertFalse(scroll.isVisible(), "the grid must be hidden");
            assertEquals("Nessun annuncio", count.getText());
        }

        @Test
        @DisplayName("criteria 1 and 7: two listings without photos → two cards, both with the placeholder")
        void listingsBecomeCards() throws Exception {
            Item hammer = new Item("Martello", null, new BigDecimal("3.00"), BigDecimal.ZERO,
                    OWNER, DIY, CASSINO);
            // Listings read from the database always have an id: refresh() looks
            // up their covers by id, so the test gives them one too.
            ReflectionTestUtils.setField(hammer, "id", 2L);
            ItemListController controller = controller(List.of(drill(), hammer));
            onFx(() -> Navigator.load(ItemListController.FXML_FILE, controller));

            FlowPane grid = field(controller, "cardPane", FlowPane.class);
            Label empty = field(controller, "emptyLabel", Label.class);
            Label count = field(controller, "countLabel", Label.class);

            assertEquals(2, grid.getChildren().size());
            for (Node child : grid.getChildren()) {
                ItemCard card = assertInstanceOfCard(child);
                Image cover = coverOf(card).getImage();
                assertNotNull(cover, "a card must never have an empty cover");
                assertFalse(cover.isError());
                // Same picture as segnaposto.png (the controller loads its own copy).
                assertEquals(placeholder.getWidth(), cover.getWidth(), 0.0001);
                assertEquals(placeholder.getHeight(), cover.getHeight(), 0.0001);
            }
            assertEquals("Trapano a percussione",
                    ((ItemCard) grid.getChildren().get(0)).getItem().getTitle());
            assertFalse(empty.isVisible());
            assertEquals("2 annunci", count.getText());
        }
    }

    // ======================================================== covers (task #142)

    @Nested
    @DisplayName("covers read by the service (task #142)")
    class Covers {

        @Test
        @DisplayName("criteria 2 and 7: the cover from the service goes to its card, the other card keeps the placeholder")
        void coversReachTheRightCards() throws Exception {
            Item drill = drill();
            Item hammer = new Item("Martello", null, new BigDecimal("3.00"), BigDecimal.ZERO,
                    OWNER, DIY, CASSINO);
            ReflectionTestUtils.setField(hammer, "id", 2L);
            List<Item> results = List.of(drill, hammer);

            // A 40 × 30 PNG: a size different from segnaposto.png, so the two are told apart.
            SearchService search = searchReturning(results);
            when(search.coverThumbnails(results)).thenReturn(Map.of(1L, pngBytes(40, 30)));
            ItemListController controller = controller(search);

            onFx(() -> Navigator.load(ItemListController.FXML_FILE, controller));

            FlowPane grid = field(controller, "cardPane", FlowPane.class);
            Image drillCover = coverOf((ItemCard) grid.getChildren().get(0)).getImage();
            Image hammerCover = coverOf((ItemCard) grid.getChildren().get(1)).getImage();

            // Trapano: its own cover, the 40 × 30 image.
            assertEquals(40, drillCover.getWidth(), 0.0001);
            assertEquals(30, drillCover.getHeight(), 0.0001);
            // Martello: not in the map, so the placeholder (criterion 7).
            assertEquals(placeholder.getWidth(), hammerCover.getWidth(), 0.0001);
            assertEquals(placeholder.getHeight(), hammerCover.getHeight(), 0.0001);

            // One call for the whole list, not one per card (criterion 8).
            verify(search, times(1)).coverThumbnails(any());
        }
    }

    // =================================================================== helpers

    /**
     * Starts JavaFX once for the whole test run, with Monocle headless and
     * software rendering: no window, no screen needed.
     */
    private static void startHeadlessToolkit() throws InterruptedException {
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
        // Keep JavaFX alive between test classes even with no window open.
        Platform.setImplicitExit(false);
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

    /** A listing at 8.50 € a day: the example of criterion 3. */
    private static Item drill() {
        Item drill = new Item("Trapano a percussione", "Con valigetta", new BigDecimal("8.50"),
                new BigDecimal("20.00"), OWNER, DIY, CASSINO);
        ReflectionTestUtils.setField(drill, "id", 1L);
        return drill;
    }

    /**
     * A controller whose services are Mockito stubs: the search returns the
     * given listings, the menus are empty and nobody is logged in.
     * No database is involved: the queries are tested in ItemFilterQueryTest.
     */
    private static ItemListController controller(List<Item> results) {
        return controller(searchReturning(results));
    }

    /** A search stub that returns the given listings; with no other setting it gives no cover. */
    private static SearchService searchReturning(List<Item> results) {
        SearchService search = mock(SearchService.class);
        when(search.filter(any(), any())).thenReturn(results);
        try {
            when(search.search(any())).thenReturn(results);
        } catch (InvalidSearchException impossible) {
            throw new AssertionError(impossible);
        }
        return search;
    }

    /** A controller around the given search stub, with empty menus and nobody logged in. */
    private static ItemListController controller(SearchService search) {
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.empty());
        return new ItemListController(search, catalog, auth, item -> { });
    }

    /** A controller with only the placeholder set, as initialize() would do. */
    private static ItemListController controllerWithPlaceholder() throws Exception {
        ItemListController controller = controller(List.of());
        Field image = ItemListController.class.getDeclaredField("placeholder");
        image.setAccessible(true);
        image.set(controller, placeholder);
        return controller;
    }

    /** Calls the private ItemListController.card(item, cover, owned) used by refresh(). */
    private static ItemCard cardOf(ItemListController controller, Item item, byte[] cover) throws Exception {
        Method card = ItemListController.class.getDeclaredMethod("card", Item.class, byte[].class, boolean.class);
        card.setAccessible(true);
        return (ItemCard) card.invoke(controller, item, cover, false);
    }

    /** The cover of a card: the first child, above the texts. */
    private static ImageView coverOf(ItemCard card) {
        return (ImageView) card.getChildren().get(0);
    }

    private static ItemCard assertInstanceOfCard(Node node) {
        assertTrue(node instanceof ItemCard, "every element of the grid must be an ItemCard, found " + node);
        return (ItemCard) node;
    }

    /** All the texts of the labels inside a card, normalising the non-breaking space before "€". */
    private static List<String> labelTexts(Parent parent) {
        List<String> texts = new ArrayList<>();
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Label label) {
                texts.add(label.getText().replace(' ', ' '));
            }
            if (child instanceof VBox box) {
                texts.addAll(labelTexts(box));
            }
        }
        return texts;
    }

    private static <T> T field(Object owner, String name, Class<T> type) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(owner));
    }

    /** A real PNG of the given size, written in memory: a cover that is not the placeholder. */
    private static byte[] pngBytes(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out), "no PNG writer available");
        return out.toByteArray();
    }

    /** The bytes of segnaposto.png: a real PNG to use as a cover. */
    private static byte[] pngBytes() throws Exception {
        try (InputStream in = ItemListController.class.getResourceAsStream(ItemListController.PLACEHOLDER_IMAGE)) {
            assertNotNull(in);
            return in.readAllBytes();
        }
    }
}
