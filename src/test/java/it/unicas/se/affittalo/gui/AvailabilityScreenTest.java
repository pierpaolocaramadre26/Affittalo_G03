package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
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

@DisplayName("Availability screen (task #108)")
class AvailabilityScreenTest {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";

    private static Document availabilityFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        availabilityFxml = parse(AvailabilityController.FXML_FILE);
    }

    @Nested
    @DisplayName("disponibilita.fxml and AvailabilityController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares AvailabilityController as its controller")
        void declaresTheController() {
            assertEquals(AvailabilityController.class.getName(),
                    availabilityFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            Set<String> ids = fxIds(availabilityFxml);
            List<String> missing = new ArrayList<>();
            for (Field field : AvailabilityController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                    missing.add(field.getName());
                }
            }
            assertTrue(missing.isEmpty(), "fx:id missing in disponibilita.fxml: " + missing);
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            Set<String> methods = new HashSet<>();
            for (Method method : AvailabilityController.class.getDeclaredMethods()) {
                if (method.isAnnotationPresent(FXML.class)) {
                    methods.add(method.getName());
                }
            }
            List<String> missing = new ArrayList<>();
            for (Element element : allElements(availabilityFxml)) {
                String handler = element.getAttribute("onAction");
                if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                    missing.add(handler);
                }
            }
            assertTrue(missing.isEmpty(), "Handlers not found in AvailabilityController: " + missing);
        }
    }

    @Nested
    @DisplayName("contents of the screen")
    class Contents {

        @Test
        @DisplayName("a table of the periods with the columns «Dal», «Al», «Giorni»")
        void periodTable() {
            assertEquals("TableView", byId("periodTable").getTagName());
            assertEquals("Dal", byId("startColumn").getAttribute("text"));
            assertEquals("Al", byId("endColumn").getAttribute("text"));
            assertEquals("Giorni", byId("daysColumn").getAttribute("text"));
        }

        @Test
        @DisplayName("two date pickers with a calendar")
        void twoDatePickers() {
            assertEquals("DatePicker", byId("startPicker").getTagName());
            assertEquals("DatePicker", byId("endPicker").getTagName());
        }

        @Test
        @DisplayName("the buttons «Aggiungi periodo» and «Elimina»")
        void buttons() {
            assertEquals("#onAdd", byText("Button", "Aggiungi periodo").getAttribute("onAction"));
            assertEquals("#onDelete", byText("Button", "Elimina").getAttribute("onAction"));
        }

        @Test
        @DisplayName("an error label under each date")
        void errorLabels() {
            assertEquals("errore-campo", byId("startError").getAttribute("styleClass"));
            assertEquals("errore-campo", byId("endError").getAttribute("styleClass"));
        }
    }

    @Nested
    @DisplayName("formatting")
    class Formatting {

        @Test
        @DisplayName("dates as dd/MM/yyyy")
        void date() {
            assertEquals("05/12/2026", AvailabilityController.formatDate(LocalDate.of(2026, 12, 5)));
            assertEquals("", AvailabilityController.formatDate(null));
        }

        @Test
        @DisplayName("the period in the confirmation window")
        void period() {
            assertEquals("Dal 05/12/2026 al 10/12/2026",
                    AvailabilityController.describePeriod(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 10)));
        }

        @Test
        @DisplayName("days counted with both ends: «1 giorno», «6 giorni»")
        void days() {
            LocalDate day = LocalDate.of(2026, 12, 5);
            assertEquals("1 giorno", AvailabilityController.describeDays(day, day));
            assertEquals("6 giorni", AvailabilityController.describeDays(day, day.plusDays(5)));
        }
    }

    @Nested
    @DisplayName("the «Disponibilità» button on the card")
    class OwnerButton {

        @Test
        @DisplayName("the text of the button")
        void text() {
            assertEquals("Disponibilità", ItemListController.AVAILABILITY_BUTTON);
        }

        @Test
        @DisplayName("is shown only when the logged user is the owner")
        void onlyForTheOwner() {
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
    }

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = AvailabilityScreenTest.class.getResourceAsStream(FXML_FOLDER + fxmlFile)) {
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
        for (Element element : allElements(availabilityFxml)) {
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("No node with fx:id " + fxId);
    }

    private static Element byText(String tag, String text) {
        for (Element element : allElements(availabilityFxml)) {
            if (element.getTagName().equals(tag) && text.equals(element.getAttribute("text"))) {
                return element;
            }
        }
        throw new AssertionError("No " + tag + " with text «" + text + "»");
    }
}
