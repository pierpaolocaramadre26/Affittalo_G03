package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@DisplayName("Search fields of the list screen (task #112)")
class ItemListSearchFieldsTest {

    private static Document listFxml;

    @BeforeAll
    static void readFxml() throws Exception {
        try (InputStream in = ItemListSearchFieldsTest.class.getResourceAsStream(
                "/it/unicas/se/affittalo/gui/" + ItemListController.FXML_FILE)) {
            assertNotNull(in, "elenco.fxml not found on the classpath");
            listFxml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
    }

    @Test
    @DisplayName("the filter bar has «Cerca», «Dal», «Al», «Prezzo minimo» and «Prezzo massimo»")
    void labels() {
        assertNotNull(byText("Label", "Cerca"));
        assertNotNull(byText("Label", "Dal"));
        assertNotNull(byText("Label", "Al"));
        assertNotNull(byText("Label", "Prezzo minimo"));
        assertNotNull(byText("Label", "Prezzo massimo"));
    }

    @Test
    @DisplayName("keyword and price are text fields, the dates are date pickers")
    void controls() {
        assertEquals("TextField", byId("keywordField").getTagName());
        assertEquals("DatePicker", byId("fromPicker").getTagName());
        assertEquals("DatePicker", byId("toPicker").getTagName());
        assertEquals("TextField", byId("minPriceField").getTagName());
        assertEquals("TextField", byId("maxPriceField").getTagName());
    }

    @Test
    @DisplayName("category and city are still there, next to the new fields")
    void categoryAndCityKept() {
        assertEquals("ComboBox", byId("categoryBox").getTagName());
        assertEquals("ComboBox", byId("cityBox").getTagName());
        assertEquals("#onResetFilters", byText("Button", "Azzera filtri").getAttribute("onAction"));
    }

    @Test
    @DisplayName("the messages of the service are shown under the filters")
    void errorLabel() {
        assertEquals("errore-campo", byId("searchError").getAttribute("styleClass"));
    }

    @ParameterizedTest(name = "«{0}» -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            12      | 12
            12,50   | 12.50
            12.50   | 12.50
            '  8 '  | 8
            """)
    @DisplayName("the maximum price accepts comma or point")
    void amount(String text, String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo(ItemListController.parseAmount(text)));
    }

    @Test
    @DisplayName("an empty price means no limit, a word is not a number")
    void emptyOrWrong() {
        assertNull(ItemListController.parseAmount(""));
        assertNull(ItemListController.parseAmount(null));
        assertThrows(NumberFormatException.class, () -> ItemListController.parseAmount("dieci"));
        assertEquals("Inserisci un importo in euro, per esempio 12,50", ItemListController.PRICE_NOT_A_NUMBER);
    }

    private static List<Element> allElements() {
        List<Element> elements = new ArrayList<>();
        NodeList all = listFxml.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            elements.add((Element) all.item(i));
        }
        return elements;
    }

    private static Element byId(String fxId) {
        for (Element element : allElements()) {
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("No node with fx:id " + fxId);
    }

    private static Element byText(String tag, String text) {
        for (Element element : allElements()) {
            if (element.getTagName().equals(tag) && text.equals(element.getAttribute("text"))) {
                return element;
            }
        }
        throw new AssertionError("No " + tag + " with text «" + text + "»");
    }
}
