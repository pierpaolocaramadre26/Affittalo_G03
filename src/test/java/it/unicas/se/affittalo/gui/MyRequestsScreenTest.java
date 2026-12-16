package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import javafx.fxml.FXML;

@DisplayName("«Richieste inviate» (task #125, moved into the profile by task #171)")
class MyRequestsScreenTest {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";

    private static Document requestsFxml;
    private static Document mainFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        requestsFxml = parse(MyRequestsController.FXML_FILE);
        mainFxml = parse("principale.fxml");
    }

    @Nested
    @DisplayName("richieste.fxml and MyRequestsController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares MyRequestsController as its controller")
        void declaresTheController() {
            assertEquals(MyRequestsController.class.getName(),
                    requestsFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            assertTrue(missingFields(MyRequestsController.class, requestsFxml).isEmpty(),
                    "fx:id missing in richieste.fxml: " + missingFields(MyRequestsController.class, requestsFxml));
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            assertTrue(missingHandlers(MyRequestsController.class, requestsFxml).isEmpty(),
                    "Handlers not found in MyRequestsController: "
                            + missingHandlers(MyRequestsController.class, requestsFxml));
        }

        @Test
        @DisplayName("inside the tab there is no «Torna all'elenco» and no page title: the profile has them")
        void noPageParts() {
            for (Element element : allElements(requestsFxml)) {
                assertNotEquals("Torna all'elenco", element.getAttribute("text"));
                assertNotEquals("Le mie richieste", element.getAttribute("text"));
                assertNotEquals("#onBack", element.getAttribute("onAction"));
            }
        }

        @Test
        @DisplayName("the table, the column «Pagamento» and «Paga» of task #195 are still there")
        void paymentPartsKept() {
            assertEquals("Pagamento", byId(requestsFxml, "paymentColumn").getAttribute("text"));
            assertEquals("#onPay", byId(requestsFxml, "payButton").getAttribute("onAction"));
            assertEquals("TableView", byId(requestsFxml, "requestTable").getTagName());
        }
    }

    @Nested
    @DisplayName("the top bar of principale.fxml (user story #156, criterion 8)")
    class TopBar {

        @Test
        @DisplayName("«Le mie richieste» is not in the top bar any more")
        void noButton() {
            for (Element element : allElements(mainFxml)) {
                assertNotEquals("Le mie richieste", element.getAttribute("text"));
                assertNotEquals("myRequestsButton", element.getAttribute("fx:id"));
                assertNotEquals("#onMyRequests", element.getAttribute("onAction"));
            }
        }

        @Test
        @DisplayName("MainController and Navigator have no code left for the old button")
        void noCodeLeft() {
            for (Method method : MainController.class.getDeclaredMethods()) {
                assertNotEquals("onMyRequests", method.getName());
            }
            for (Field field : MainController.class.getDeclaredFields()) {
                assertNotEquals("myRequestsButton", field.getName());
            }
            for (Method method : Navigator.class.getDeclaredMethods()) {
                assertNotEquals("openMyRequests", method.getName());
            }
        }

        @Test
        @DisplayName("MainController has a field and a handler for every fx:id and onAction left")
        void wiredToMainController() {
            assertTrue(missingFields(MainController.class, mainFxml).isEmpty(),
                    "fx:id missing in principale.fxml: " + missingFields(MainController.class, mainFxml));
            assertTrue(missingHandlers(MainController.class, mainFxml).isEmpty(),
                    "Handlers not found in MainController: " + missingHandlers(MainController.class, mainFxml));
        }
    }

    @Nested
    @DisplayName("user story #14, criterion 10")
    class Criteria {

        @Test
        @DisplayName("the table shows item, dates of the rental, total to pay and status")
        void columns() {
            assertEquals("Oggetto", byId(requestsFxml, "itemColumn").getAttribute("text"));
            assertEquals("Date del noleggio", byId(requestsFxml, "datesColumn").getAttribute("text"));
            assertEquals("Totale da pagare", byId(requestsFxml, "totalColumn").getAttribute("text"));
            assertEquals("Stato", byId(requestsFxml, "statusColumn").getAttribute("text"));
        }

        @Test
        @DisplayName("the columns cannot be sorted: the order stays the most recent first")
        void notSortable() {
            for (String column : List.of("itemColumn", "datesColumn", "totalColumn", "statusColumn")) {
                assertEquals("false", byId(requestsFxml, column).getAttribute("sortable"), column);
            }
        }

        @Test
        @DisplayName("the status is shown with its Italian label")
        void italianStatus() {
            assertEquals("In attesa", MyRequestsController.describeStatus(BookingStatus.PENDING));
            assertEquals("Confermata", MyRequestsController.describeStatus(BookingStatus.CONFIRMED));
            assertEquals("Rifiutata", MyRequestsController.describeStatus(BookingStatus.REJECTED));
            assertEquals("In corso", MyRequestsController.describeStatus(BookingStatus.IN_PROGRESS));
            assertEquals("Conclusa", MyRequestsController.describeStatus(BookingStatus.COMPLETED));
            assertEquals("Annullata", MyRequestsController.describeStatus(BookingStatus.CANCELLED));
        }

        @Test
        @DisplayName("the total to pay is rental plus deposit, as in the summary of the request")
        void totalToPay() {
            City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
            User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
            User laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
            Item drill = new Item("Trapano", null, new BigDecimal("10.00"), new BigDecimal("50.00"), mario,
                    new Category("Fai da te"), cassino);
            LocalDate start = LocalDate.of(2026, 12, 5);
            Booking request = new Booking(drill, laura, start, start.plusDays(2));

            assertEquals(0, new BigDecimal("80.00").compareTo(MyRequestsController.totalToPay(request)));
        }

        @Test
        @DisplayName("a message when the user has no requests yet")
        void emptyMessage() {
            assertEquals("Non hai ancora inviato richieste", MyRequestsController.NO_REQUESTS);
        }

        @Test
        @DisplayName("a hidden error label for the database not reachable")
        void errorLabel() {
            assertEquals("false", byId(requestsFxml, "formError").getAttribute("visible"));
        }
    }

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = MyRequestsScreenTest.class.getResourceAsStream(FXML_FOLDER + fxmlFile)) {
            assertNotNull(in, fxmlFile + " not found on the classpath");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static List<String> missingFields(Class<?> controller, Document fxml) {
        Set<String> ids = new HashSet<>();
        for (Element element : allElements(fxml)) {
            if (element.hasAttribute("fx:id")) {
                ids.add(element.getAttribute("fx:id"));
            }
        }
        List<String> missing = new ArrayList<>();
        for (Field field : controller.getDeclaredFields()) {
            if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                missing.add(field.getName());
            }
        }
        return missing;
    }

    private static List<String> missingHandlers(Class<?> controller, Document fxml) {
        Set<String> methods = new HashSet<>();
        for (Method method : controller.getDeclaredMethods()) {
            if (method.isAnnotationPresent(FXML.class)) {
                methods.add(method.getName());
            }
        }
        List<String> missing = new ArrayList<>();
        for (Element element : allElements(fxml)) {
            String handler = element.getAttribute("onAction");
            if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                missing.add(handler);
            }
        }
        return missing;
    }

    private static List<Element> allElements(Document document) {
        List<Element> elements = new ArrayList<>();
        NodeList all = document.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            elements.add((Element) all.item(i));
        }
        return elements;
    }

    private static Element byId(Document fxml, String fxId) {
        for (Element element : allElements(fxml)) {
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("No node with fx:id " + fxId);
    }
}
