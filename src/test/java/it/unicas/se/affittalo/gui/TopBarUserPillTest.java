package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Task #216, proposed by the PO: in the top bar the name is a pill with the
 * profile photo, or the initials without a photo. The name stays the same
 * Hyperlink that opens the profile (ProfileScreenTest checks the click).
 */
@DisplayName("#216 Barra in alto: nome con la foto del profilo")
class TopBarUserPillTest {

    @Test
    @DisplayName("il nome ha come immagine la foto rotonda e le iniziali")
    void nameHasPhotoAndInitials() throws Exception {
        // One document for the three elements: nodes of different parses are never "inside" each other.
        Document fxml = parse();
        Element name = byId(fxml, "userName");
        NodeList graphic = name.getElementsByTagName("graphic");

        assertEquals(1, graphic.getLength());
        Element photo = byId(fxml, "userPhoto");
        Element initials = byId(fxml, "userInitials");
        assertEquals("ImageView", photo.getTagName());
        assertEquals("Label", initials.getTagName());
        assertTrue(isInside(photo, name));
        assertTrue(isInside(initials, name));
    }

    @Test
    @DisplayName("la pillola e i pulsanti azzurri sono definiti in stile.css")
    void stylesExist() throws Exception {
        String css;
        try (InputStream in = TopBarUserPillTest.class.getResourceAsStream("stile.css")) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(css.contains(".barra-superiore .hyperlink.nome-utente"));
        assertTrue(css.contains(".avatar-barra"));
        assertTrue(css.contains(".iniziali-barra"));
    }

    private static boolean isInside(org.w3c.dom.Node node, Element ancestor) {
        for (org.w3c.dom.Node parent = node.getParentNode(); parent != null; parent = parent.getParentNode()) {
            if (parent == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static Document parse() throws Exception {
        try (InputStream in = TopBarUserPillTest.class.getResourceAsStream("principale.fxml")) {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
    }

    private static Element byId(Document document, String id) {
        NodeList all = document.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            if (id.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("no fx:id " + id);
    }
}
