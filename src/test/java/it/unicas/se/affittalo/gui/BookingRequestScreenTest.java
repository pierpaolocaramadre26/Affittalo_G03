package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.fxml.FXML;
import javafx.scene.Node;

@DisplayName("Booking request screen (task #124)")
class BookingRequestScreenTest {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";

    private static Document requestFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        requestFxml = parse(BookingRequestController.FXML_FILE);
    }

    @Nested
    @DisplayName("richiesta.fxml and BookingRequestController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares BookingRequestController as its controller")
        void declaresTheController() {
            assertEquals(BookingRequestController.class.getName(),
                    requestFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            Set<String> ids = fxIds(requestFxml);
            List<String> missing = new ArrayList<>();
            for (Field field : BookingRequestController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                    missing.add(field.getName());
                }
            }
            assertTrue(missing.isEmpty(), "fx:id missing in richiesta.fxml: " + missing);
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            Set<String> methods = new HashSet<>();
            for (Method method : BookingRequestController.class.getDeclaredMethods()) {
                if (method.isAnnotationPresent(FXML.class)) {
                    methods.add(method.getName());
                }
            }
            List<String> missing = new ArrayList<>();
            for (Element element : allElements(requestFxml)) {
                String handler = element.getAttribute("onAction");
                if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                    missing.add(handler);
                }
            }
            assertTrue(missing.isEmpty(), "Handlers not found in BookingRequestController: " + missing);
        }
    }

    @Nested
    @DisplayName("user story #14")
    class Criteria {

        @Test
        @DisplayName("criterion 1: the «Richiedi» button opens the choice of start and end date")
        void requestButtonAndDates() {
            assertEquals("Richiedi", BookingRequestController.REQUEST_BUTTON);
            assertEquals("DatePicker", byId("startPicker").getTagName());
            assertEquals("DatePicker", byId("endPicker").getTagName());
            assertNotNull(byText("Label", "Dal"));
            assertNotNull(byText("Label", "Al"));
        }

        @Test
        @DisplayName("criterion 2: the summary shows days, price per day, rental total, deposit and total to pay")
        void summary() {
            assertNotNull(byText("Label", "Giorni"));
            assertNotNull(byText("Label", "Prezzo al giorno"));
            assertNotNull(byText("Label", "Totale noleggio"));
            assertNotNull(byText("Label", "Cauzione"));
            assertNotNull(byText("Label", "Totale da pagare"));
            assertEquals("false", byId("summaryBox").getAttribute("visible"));
        }

        @Test
        @DisplayName("criterion 3: days counted with both ends")
        void days() {
            assertEquals("1 giorno", BookingRequestController.describeDays(1));
            assertEquals("3 giorni", BookingRequestController.describeDays(3));
        }

        @Test
        @DisplayName("criterion 8: «Invia richiesta» sends, «Richiesta inviata» appears only after saving")
        void send() {
            assertEquals("#onSend", byText("Button", "Invia richiesta").getAttribute("onAction"));
            assertEquals("false", byId("doneLabel").getAttribute("visible"));
        }

        @Test
        @DisplayName("an error label under each date for the messages of the service")
        void errorLabels() {
            assertEquals("errore-campo", byId("startError").getAttribute("styleClass"));
            assertEquals("errore-campo", byId("endError").getAttribute("styleClass"));
        }
    }

    @Nested
    @DisplayName("criterion 7: the owner does not see «Richiedi»")
    class OwnerButton {

        @Test
        @DisplayName("the owner is recognised by id, a guest or another user is not the owner")
        void ownerRecognised() {
            City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
            User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
            User laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
            ReflectionTestUtils.setField(mario, "id", 1L);
            ReflectionTestUtils.setField(laura, "id", 2L);
            Item drill = new Item("Trapano", null, BigDecimal.TEN, BigDecimal.ZERO, mario,
                    new Category("Fai da te"), cassino);

            assertTrue(ItemListController.isOwner(Optional.of(mario), drill));
            assertFalse(ItemListController.isOwner(Optional.of(laura), drill));
            assertFalse(ItemListController.isOwner(Optional.empty(), drill));
        }

        @Test
        @DisplayName("the detail page has a method to add the buttons to its action box")
        void detailAcceptsActions() throws Exception {
            assertNotNull(ItemDetailController.class.getMethod("addAction", Node.class));
        }
    }

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = BookingRequestScreenTest.class.getResourceAsStream(FXML_FOLDER + fxmlFile)) {
            assertNotNull(in, fxmlFile + " not found on the classpath");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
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
        for (Element element : allElements(requestFxml)) {
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("No node with fx:id " + fxId);
    }

    private static Element byText(String tag, String text) {
        for (Element element : allElements(requestFxml)) {
            if (element.getTagName().equals(tag) && text.equals(element.getAttribute("text"))) {
                return element;
            }
        }
        throw new AssertionError("No " + tag + " with text «" + text + "»");
    }
}
