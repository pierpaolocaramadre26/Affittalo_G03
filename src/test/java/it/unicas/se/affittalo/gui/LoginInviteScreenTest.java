package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
 * The invitation to log in or to register of task #146 (user story #145),
 * without opening a window.
 *
 * <p>As in {@link ItemListScreenTest}, {@code ./mvnw test} must run without a
 * screen, so these tests check that invito-accesso.fxml and
 * LoginInviteController agree and that the texts are those of the criteria.
 */
@DisplayName("Invitation to log in or to register (task #146)")
class LoginInviteScreenTest {

    private static final String FXML_FOLDER = "/it/unicas/se/affittalo/gui/";

    /** invito-accesso.fxml, read as plain XML. */
    private static Document inviteFxml;

    /** principale.fxml, for the «Pubblica annuncio» button. */
    private static Document mainFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        inviteFxml = parse(LoginInviteController.FXML_FILE);
        mainFxml = parse("principale.fxml");
    }

    @Nested
    @DisplayName("invito-accesso.fxml and LoginInviteController")
    class Wiring {

        @Test
        @DisplayName("the FXML declares LoginInviteController as its controller")
        void declaresTheController() {
            assertEquals(LoginInviteController.class.getName(),
                    inviteFxml.getDocumentElement().getAttribute("fx:controller"));
        }

        @Test
        @DisplayName("every @FXML field of the controller has a node with the same fx:id")
        void everyFieldHasANode() {
            Set<String> ids = fxIds(inviteFxml);
            List<String> missing = new ArrayList<>();
            for (Field field : LoginInviteController.class.getDeclaredFields()) {
                if (field.isAnnotationPresent(FXML.class) && !ids.contains(field.getName())) {
                    missing.add(field.getName());
                }
            }
            assertTrue(missing.isEmpty(), "fx:id missing in invito-accesso.fxml: " + missing);
        }

        @Test
        @DisplayName("every onAction of the FXML names an @FXML method of the controller")
        void everyHandlerExists() {
            Set<String> methods = new HashSet<>();
            for (Method method : LoginInviteController.class.getDeclaredMethods()) {
                if (method.isAnnotationPresent(FXML.class)) {
                    methods.add(method.getName());
                }
            }
            List<String> missing = new ArrayList<>();
            for (Element element : allElements(inviteFxml)) {
                String handler = element.getAttribute("onAction");
                if (!handler.isEmpty() && !methods.contains(handler.substring(1))) {
                    missing.add(handler);
                }
            }
            assertTrue(missing.isEmpty(), "Handlers not found in LoginInviteController: " + missing);
        }

        @Test
        @DisplayName("Navigator has openLoginInvite(String)")
        void navigatorOpensTheInvite() throws Exception {
            assertNotNull(Navigator.class.getMethod("openLoginInvite", String.class));
        }
    }

    @Nested
    @DisplayName("user story #145")
    class Criteria {

        @Test
        @DisplayName("criterion 1: «Pubblica annuncio» is not disabled in the FXML")
        void publishButtonEnabled() {
            Element publish = byId(mainFxml, "publishButton");
            assertEquals("Pubblica annuncio", publish.getAttribute("text"));
            assertFalse(publish.hasAttribute("disable"));
            assertEquals("#onPublish", publish.getAttribute("onAction"));
        }

        @Test
        @DisplayName("criterion 2: «Solo gli utenti registrati possono pubblicare un annuncio»")
        void publishMessage() {
            assertEquals("Solo gli utenti registrati possono pubblicare un annuncio",
                    LoginInviteController.PUBLISH_MESSAGE);
        }

        @Test
        @DisplayName("criterion 3: «Solo gli utenti registrati possono richiedere un noleggio»")
        void requestMessage() {
            assertEquals("Solo gli utenti registrati possono richiedere un noleggio",
                    LoginInviteController.REQUEST_MESSAGE);
        }

        @Test
        @DisplayName("criteria 2 and 3: the window shows the message it receives")
        void showsTheMessageReceived() {
            assertEquals("Label", byId(inviteFxml, "messageLabel").getTagName());
            assertEquals("true", byId(inviteFxml, "messageLabel").getAttribute("wrapText"));
            assertEquals(LoginInviteController.REQUEST_MESSAGE,
                    new LoginInviteController(LoginInviteController.REQUEST_MESSAGE).message());
        }

        @Test
        @DisplayName("criterion 4: two buttons, «Accedi» and «Registrati»")
        void twoButtons() {
            assertEquals(2, inviteFxml.getElementsByTagName("Button").getLength());
            assertNotNull(byText("Button", "Accedi"));
            assertNotNull(byText("Button", "Registrati"));
        }

        @Test
        @DisplayName("criterion 5: «Accedi» calls onLogin")
        void loginButton() {
            assertEquals("#onLogin", byText("Button", "Accedi").getAttribute("onAction"));
        }

        @Test
        @DisplayName("criterion 6: «Registrati» calls onRegister")
        void registerButton() {
            assertEquals("#onRegister", byText("Button", "Registrati").getAttribute("onAction"));
        }

        @Test
        @DisplayName("criterion 7: closed with the X, no choice is made")
        void closedWithoutChoosing() {
            LoginInviteController controller = new LoginInviteController(LoginInviteController.PUBLISH_MESSAGE);
            assertEquals(LoginInviteController.Choice.NONE, controller.choice());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = LoginInviteScreenTest.class.getResourceAsStream(FXML_FOLDER + fxmlFile)) {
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

    private static Element byId(Document document, String fxId) {
        for (Element element : allElements(document)) {
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("No node with fx:id " + fxId);
    }

    private static Element byText(String tag, String text) {
        for (Element element : allElements(inviteFxml)) {
            if (element.getTagName().equals(tag) && text.equals(element.getAttribute("text"))) {
                return element;
            }
        }
        throw new AssertionError("No " + tag + " with text «" + text + "»");
    }
}
