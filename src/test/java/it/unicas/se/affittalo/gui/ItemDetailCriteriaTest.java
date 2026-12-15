package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;

@DisplayName("Listing details, user story #97 (task #104)")
class ItemDetailCriteriaTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static Document detailFxml;

    @BeforeAll
    static void setUp() throws Exception {
        try (InputStream in = ItemDetailCriteriaTest.class.getResourceAsStream(
                "/it/unicas/se/affittalo/gui/" + ItemDetailController.FXML_FILE)) {
            assertNotNull(in, "scheda.fxml not found on the classpath");
            detailFxml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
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

    @Nested
    @DisplayName("scheda.fxml and ItemDetailController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares ItemDetailController as its controller")
        void declaresTheController() {
            assertEquals(ItemDetailController.class.getName(),
                    detailFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            Set<String> ids = new HashSet<>();
            for (Element element : allElements()) {
                if (element.hasAttribute("fx:id")) {
                    ids.add(element.getAttribute("fx:id"));
                }
            }
            List<String> missing = new ArrayList<>();
            for (Field field : ItemDetailController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                    missing.add(field.getName());
                }
            }
            assertTrue(missing.isEmpty(), "fx:id missing in scheda.fxml: " + missing);
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            Set<String> methods = new HashSet<>();
            for (Method method : ItemDetailController.class.getDeclaredMethods()) {
                if (method.isAnnotationPresent(FXML.class)) {
                    methods.add(method.getName());
                }
            }
            List<String> missing = new ArrayList<>();
            for (Element element : allElements()) {
                String handler = element.getAttribute("onAction");
                if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                    missing.add(handler);
                }
            }
            assertTrue(missing.isEmpty(), "Handlers not found in ItemDetailController: " + missing);
        }
    }

    @Nested
    @DisplayName("the criteria of the story")
    class Criteria {

        @Test
        @DisplayName("criterion 1: a click on a card of the list opens the details of that listing")
        void clickOpensTheListing() throws Exception {
            Item drill = item("Trapano", "Con valigetta", "8.50", "20");
            AtomicReference<Item> opened = new AtomicReference<>();
            ItemCard card = onFx(() -> new ItemCard(drill, null));
            card.setOnItemSelected(item -> opened.set(item));

            onFx(() -> {
                card.getOnMouseClicked().handle(null);
                return null;
            });

            assertSame(drill, opened.get());
        }

        @Test
        @DisplayName("criterion 2: the details show every field of the listing")
        void everyField() throws Exception {
            ItemDetailController controller = load(item("Tenda 4 posti", "Con zanzariera", "15", "50"));

            assertEquals("Tenda 4 posti", text(controller, "titleLabel"));
            assertEquals("Con zanzariera", text(controller, "descriptionLabel"));
            assertEquals("Campeggio", text(controller, "categoryLabel"));
            assertEquals("Cassino (FR)", text(controller, "cityLabel"));
            assertEquals("15,00 € al giorno", text(controller, "priceLabel"));
            assertEquals("50,00 €", text(controller, "depositLabel"));
            assertEquals("Laura Bianchi", text(controller, "ownerLabel"));
            assertEquals("03/12/2026", text(controller, "publishedLabel"));
        }

        @Test
        @DisplayName("criterion 2: the labels of the fields are on the screen")
        void fieldLabels() {
            for (String label : List.of("Descrizione", "Prezzo al giorno", "Cauzione", "Proprietario", "Pubblicato il")) {
                boolean found = false;
                for (Element element : allElements()) {
                    if (element.getTagName().equals("Label") && label.equals(element.getAttribute("text"))) {
                        found = true;
                    }
                }
                assertTrue(found, "missing label «" + label + "»");
            }
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource(delimiter = '|', textBlock = """
                0       | 0,00 €
                8       | 8,00 €
                8.5     | 8,50 €
                0.05    | 0,05 €
                1250    | 1.250,00 €
                999999.99 | 999.999,99 €
                """)
        @DisplayName("criterion 3: amounts in euro with two decimals")
        void twoDecimals(String amount, String expected) {
            assertEquals(expected, normalise(ItemDetailController.formatEuro(new BigDecimal(amount))));
        }

        @Test
        @DisplayName("criterion 3: the deposit of zero is shown as 0,00 €")
        void zeroDeposit() throws Exception {
            ItemDetailController controller = load(item("Trapano", "x", "8.5", "0"));

            assertEquals("8,50 € al giorno", text(controller, "priceLabel"));
            assertEquals("0,00 €", text(controller, "depositLabel"));
        }

        @Test
        @DisplayName("criterion 4: no description, or only spaces, shows «Nessuna descrizione»")
        void noDescription() throws Exception {
            assertEquals("Nessuna descrizione", text(load(item("Trapano", null, "8.5", "0")), "descriptionLabel"));
            assertEquals("Nessuna descrizione", text(load(item("Trapano", "   ", "8.5", "0")), "descriptionLabel"));
        }

        @Test
        @DisplayName("criterion 5: «Torna all'elenco» runs the handler that shows the list again")
        void backToTheList() throws Exception {
            AtomicBoolean back = new AtomicBoolean();
            ItemDetailController controller = new ItemDetailController(item("Trapano", null, "8.5", "0"));
            controller.setOnBack(() -> back.set(true));
            onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));

            Method onBack = ItemDetailController.class.getDeclaredMethod("onBack");
            onBack.setAccessible(true);
            onFx(() -> onBack.invoke(controller));

            assertTrue(back.get());
            boolean found = false;
            for (Element element : allElements()) {
                if ("Torna all'elenco".equals(element.getAttribute("text"))
                        && "#onBack".equals(element.getAttribute("onAction"))) {
                    found = true;
                }
            }
            assertTrue(found, "no «Torna all'elenco» button that calls onBack");
        }

        @Test
        @DisplayName("criterion 6: the details open without any logged user, the controller needs only the item")
        void withoutLogin() throws Exception {
            assertNotNull(ItemDetailController.class.getConstructor(Item.class));
            assertEquals("Trapano", text(load(item("Trapano", null, "8.5", "0")), "titleLabel"));
        }
    }

    private static ItemDetailController load(Item item) throws Exception {
        ItemDetailController controller = new ItemDetailController(item);
        onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));
        return controller;
    }

    private static Item item(String title, String description, String price, String deposit) {
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User owner = new User("Laura", "Bianchi", "laura@example.com", "x".repeat(60), cassino);
        Item item = new Item(title, description, new BigDecimal(price), new BigDecimal(deposit), owner,
                new Category("Campeggio"), cassino);
        ReflectionTestUtils.setField(item, "id", 7L);
        ReflectionTestUtils.setField(item, "publishedAt", LocalDateTime.of(2026, 12, 3, 9, 45));
        return item;
    }

    private static List<Element> allElements() {
        List<Element> elements = new ArrayList<>();
        NodeList all = detailFxml.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            elements.add((Element) all.item(i));
        }
        return elements;
    }

    private static String text(ItemDetailController controller, String fxId) throws Exception {
        Field field = ItemDetailController.class.getDeclaredField(fxId);
        field.setAccessible(true);
        return normalise(((Labeled) field.get(controller)).getText());
    }

    private static String normalise(String text) {
        return text.replace(' ', ' ').replace(' ', ' ');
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
