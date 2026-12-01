package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javafx.fxml.FXML;

/**
 * The list screen of task #71 without opening a window.
 *
 * <p>Starting JavaFX in a test needs a screen, and {@code ./mvnw test} must
 * run anywhere (user story #84). So these tests check what can go wrong
 * without one:
 * <ul>
 *   <li>the FXML file and the controller agree: every {@code @FXML} field has
 *       a node with that {@code fx:id} and every {@code onAction} names a real
 *       method. A mismatch would only show up when the screen is opened, as a
 *       {@code NullPointerException} or a {@code LoadException};</li>
 *   <li>the texts are exactly those of user story #8;</li>
 *   <li>the formatting of amounts and of the counter.</li>
 * </ul>
 * The filtering itself is tested on H2 in {@code ItemFilterQueryTest} (task #72).
 */
@DisplayName("List of listings screen (task #71)")
class ItemListScreenTest {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";

    /** elenco.fxml, read as plain XML. */
    private static Document listFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        listFxml = parse(ItemListController.FXML_FILE);
    }

    @Nested
    @DisplayName("elenco.fxml and ItemListController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares ItemListController as its controller")
        void declaresTheController() {
            assertEquals(ItemListController.class.getName(),
                    listFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            Set<String> ids = fxIds(listFxml);
            List<String> missing = new ArrayList<>();
            for (Field field : ItemListController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                    missing.add(field.getName());
                }
            }
            assertTrue(missing.isEmpty(), "fx:id missing in elenco.fxml: " + missing);
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            Set<String> methods = new HashSet<>();
            for (Method method : ItemListController.class.getDeclaredMethods()) {
                if (method.isAnnotationPresent(FXML.class)) {
                    methods.add(method.getName());
                }
            }
            List<String> missing = new ArrayList<>();
            for (Element element : allElements(listFxml)) {
                String handler = element.getAttribute("onAction");
                if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                    missing.add(handler);
                }
            }
            assertTrue(missing.isEmpty(), "Handlers not found in ItemListController: " + missing);
        }

        @Test
        @DisplayName("the main window has the container the list is loaded into")
        void mainWindowHasTheContainer() throws Exception {
            assertTrue(fxIds(parse("principale.fxml")).contains("listContainer"));
        }
    }

    @Nested
    @DisplayName("texts of user story #8")
    class Texts {

        @Test
        @DisplayName("criterion 7: «Nessun annuncio trovato»")
        void noResultsMessage() {
            assertEquals("Nessun annuncio trovato", ItemListController.NO_RESULTS);
            assertEquals(ItemListController.NO_RESULTS, byId("emptyLabel").getAttribute("text"));
        }

        @Test
        @DisplayName("criterion 6: the «Azzera filtri» button calls onResetFilters")
        void resetButton() {
            Element reset = byText("Button", "Azzera filtri");
            assertEquals("#onResetFilters", reset.getAttribute("onAction"));
        }

        @Test
        @DisplayName("criteria 3 and 4: the menus are labelled «Categoria» and «Città»")
        void filterLabels() {
            assertNotNull(byText("Label", "Categoria"));
            assertNotNull(byText("Label", "Città"));
        }

        @Test
        @DisplayName("criterion 2: columns title, price per day, deposit and city, in this order")
        void columns() {
            List<String> headers = new ArrayList<>();
            NodeList columns = listFxml.getElementsByTagName("TableColumn");
            for (int i = 0; i < columns.getLength(); i++) {
                headers.add(((Element) columns.item(i)).getAttribute("text"));
            }
            assertEquals(List.of("Titolo", "Prezzo al giorno", "Cauzione", "Città"), headers);
        }
    }

    @Nested
    @DisplayName("formatting")
    class Formatting {

        @Test
        @DisplayName("amounts in euro, Italian style: comma for the cents, symbol after")
        void euro() {
            // The Italian format puts a non-breaking space before "€": normalised here.
            assertEquals("12,50 €", plain(ItemListController.formatEuro(new BigDecimal("12.50"))));
            assertEquals("0,00 €", plain(ItemListController.formatEuro(BigDecimal.ZERO)));
            assertEquals("1.250,00 €", plain(ItemListController.formatEuro(new BigDecimal("1250"))));
        }

        @Test
        @DisplayName("the counter: «Nessun annuncio», «1 annuncio», «N annunci»")
        void counter() {
            assertEquals("Nessun annuncio", ItemListController.describeCount(0));
            assertEquals("1 annuncio", ItemListController.describeCount(1));
            assertEquals("200 annunci", ItemListController.describeCount(200));
        }

        private String plain(String text) {
            return text.replace(' ', ' ');
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = ItemListScreenTest.class.getResourceAsStream(FXML_FOLDER + fxmlFile)) {
            assertNotNull(in, fxmlFile + " not found on the classpath");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // Not namespace-aware: "fx:id" is then a plain attribute name.
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static List<Element> allElements(Document document) {
        List<Element> elements = new ArrayList<>();
        NodeList all = document.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            elements.add((Element) all.item(i));
        }
        return elements;
    }

    private static Set<String> fxIds(Document document) {
        Set<String> ids = new HashSet<>();
        for (Element element : allElements(document)) {
            if (element.hasAttribute("fx:id")) {
                ids.add(element.getAttribute("fx:id"));
            }
        }
        return ids;
    }

    private static Element byId(String fxId) {
        return allElements(listFxml).stream()
                .filter(e -> fxId.equals(e.getAttribute("fx:id")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No node with fx:id " + fxId));
    }

    private static Element byText(String tag, String text) {
        return allElements(listFxml).stream()
                .filter(e -> e.getTagName().equals(tag) && text.equals(e.getAttribute("text")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No " + tag + " with text «" + text + "»"));
    }
}
