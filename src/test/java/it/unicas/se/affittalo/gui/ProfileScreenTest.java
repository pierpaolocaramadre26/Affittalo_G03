package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.ListingService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;

@DisplayName("«Il mio profilo» (task #169)")
class ProfileScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");

    @BeforeAll
    static void startJavaFxWithoutWindows() throws Exception {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criterion 1: in principale.fxml the name is a Hyperlink that calls onProfile")
    void nameInTheTopBarOpensTheProfile() throws Exception {
        Element name = byId(parse("principale.fxml"), "userName");

        assertEquals("Hyperlink", name.getTagName());
        assertEquals("#onProfile", name.getAttribute("onAction"));
        assertEquals("nome-utente", name.getAttribute("styleClass"));
        Method handler = MainController.class.getDeclaredMethod("onProfile");
        assertTrue(handler.isAnnotationPresent(FXML.class));
    }

    @Test
    @DisplayName("criterion 2: name and surname, email, city and «Iscritto dal gg/mm/aaaa»")
    void header() throws Exception {
        Parent view = open(listingsReturning(List.of()));

        assertEquals("Mario Rossi", label(view, "nameLabel").getText());
        assertEquals("mario.rossi@example.com", label(view, "emailLabel").getText());
        assertEquals("Cassino (FR)", label(view, "cityLabel").getText());
        assertEquals("Iscritto dal 03/02/2026", label(view, "memberSinceLabel").getText());
    }

    @Test
    @DisplayName("criterion 3: the tabs «I miei annunci» and «Richieste inviate», in this order, not closable")
    void tabs() throws Exception {
        TabPane tabs = tabs(open(listingsReturning(List.of())));

        assertEquals(List.of("I miei annunci", "Richieste inviate"),
                tabs.getTabs().stream().map(Tab::getText).toList());
        assertEquals(TabPane.TabClosingPolicy.UNAVAILABLE, tabs.getTabClosingPolicy());
        assertSame(tabs.getTabs().get(0), tabs.getSelectionModel().getSelectedItem());
    }

    @Test
    @DisplayName("criterion 4: title, price per day in euro and publication date, in the order of the service")
    void myListings() throws Exception {
        Item ladder = item(2L, "Scala", "5.00", LocalDateTime.of(2026, 12, 1, 10, 0));
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        TableView<Item> table = table(open(listingsReturning(List.of(ladder, drill))));

        assertEquals(List.of(ladder, drill), table.getItems());
        assertEquals(List.of("Titolo", "Prezzo al giorno", "Data di pubblicazione"),
                table.getColumns().stream().map(column -> column.getText()).toList());
        assertEquals(List.of("Scala", ItemCard.formatEuro(new BigDecimal("5.00")), "01/12/2026"), row(table, 0));
        assertEquals(List.of("Trapano", ItemCard.formatEuro(new BigDecimal("8.50")), "03/11/2026"), row(table, 1));
    }

    @Test
    @DisplayName("criterion 5: a double click on a row opens that listing; a single click or an empty row does nothing")
    void doubleClickOpensTheListing() throws Exception {
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        AtomicReference<Item> opened = new AtomicReference<>();
        Parent view = open(listingsReturning(List.of(drill)), () -> { }, opened::set);
        TableView<Item> table = table(view);

        TableRow<Item> filled = onFx(() -> rowAt(table, 0));
        TableRow<Item> empty = onFx(() -> rowAt(table, 5));

        onFx(() -> {
            filled.fireEvent(click(1));
            empty.fireEvent(click(2));
            return null;
        });
        assertNull(opened.get());

        onFx(() -> {
            filled.fireEvent(click(2));
            return null;
        });
        assertSame(drill, opened.get());
    }

    @Test
    @DisplayName("criterion 6: no listing → «Non hai ancora pubblicato annunci»")
    void emptyMessage() throws Exception {
        TableView<Item> table = table(open(listingsReturning(List.of())));

        assertTrue(table.getItems().isEmpty());
        assertEquals("Non hai ancora pubblicato annunci", ((Label) table.getPlaceholder()).getText());
    }

    @Test
    @DisplayName("criterion 9: «Torna all'elenco» runs the handler that shows the list again")
    void backToTheList() throws Exception {
        AtomicBoolean wentBack = new AtomicBoolean();
        Parent view = open(listingsReturning(List.of()), () -> wentBack.set(true), item -> { });

        Button back = (Button) ((HBox) view.getChildrenUnmodifiable().get(0))
                .getChildren().get(0);
        assertEquals("Torna all'elenco", back.getText());
        onFx(() -> {
            back.fire();
            return null;
        });

        assertTrue(wentBack.get());
    }

    @Test
    @DisplayName("database not reachable: the usual message and an empty table")
    void databaseDown() throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.myListings())
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));
        Parent view = open(listings);

        Label error = label(view, "formError");
        assertTrue(error.isVisible());
        assertEquals(DatabaseUnavailableException.MESSAGE, error.getText());
        assertTrue(table(view).getItems().isEmpty());
    }

    @Test
    @DisplayName("nobody logged in: no crash, empty header and table, no error message")
    void nobodyLoggedIn() throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.empty());
        ListingService listings = mock(ListingService.class);
        when(listings.myListings()).thenThrow(new NotLoggedInException());
        Parent view = open(auth, listings, () -> { }, item -> { });

        assertEquals("", label(view, "nameLabel").getText());
        assertFalse(label(view, "memberSinceLabel").isVisible());
        assertFalse(label(view, "formError").isVisible());
        assertTrue(table(view).getItems().isEmpty());
    }

    private static User mario() {
        User mario = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(mario, "registeredAt", LocalDateTime.of(2026, 2, 3, 18, 30));
        return mario;
    }

    private static Item item(long id, String title, String pricePerDay, LocalDateTime publishedAt) {
        Item item = new Item(title, null, new BigDecimal(pricePerDay), new BigDecimal("20.00"), mario(), DIY, CASSINO);
        ReflectionTestUtils.setField(item, "id", id);
        ReflectionTestUtils.setField(item, "publishedAt", publishedAt);
        return item;
    }

    private static ListingService listingsReturning(List<Item> mine) throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.myListings()).thenReturn(mine);
        return listings;
    }

    private static Parent open(ListingService listings) throws Exception {
        return open(listings, () -> { }, item -> { });
    }

    private static Parent open(ListingService listings, Runnable back, Consumer<Item> openItem) throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario()));
        return open(auth, listings, back, openItem);
    }

    private static Parent open(AuthService auth, ListingService listings, Runnable back, Consumer<Item> openItem)
            throws Exception {
        ProfileController controller = new ProfileController(auth, listings);
        controller.setOnBack(back);
        controller.setOnItemSelected(openItem);
        return onFx(() -> Navigator.load(ProfileController.FXML_FILE, controller));
    }

    private static Label label(Parent view, String fxId) {
        Label label = (Label) view.lookup("#" + fxId);
        assertNotNull(label, "No label " + fxId);
        return label;
    }

    private static TabPane tabs(Parent view) {
        TabPane tabs = (TabPane) view.lookup("#profileTabs");
        assertNotNull(tabs, "No TabPane");
        return tabs;
    }

    @SuppressWarnings("unchecked")
    private static TableView<Item> table(Parent view) {
        Parent content = (Parent) tabs(view).getTabs().get(0).getContent();
        TableView<Item> table = (TableView<Item>) content.lookup("#listingTable");
        assertNotNull(table, "No table in «I miei annunci»");
        return table;
    }

    private static List<Object> row(TableView<Item> table, int index) {
        return table.getColumns().stream()
                .map(column -> (Object) column.getCellObservableValue(index).getValue())
                .toList();
    }

    private static TableRow<Item> rowAt(TableView<Item> table, int index) {
        TableRow<Item> row = table.getRowFactory().call(table);
        row.updateTableView(table);
        row.updateIndex(index);
        return row;
    }

    private static MouseEvent click(int count) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, count,
                false, false, false, false, true, false, false, true, false, true, null);
    }

    private static Document parse(String fxmlFile) throws Exception {
        try (InputStream in = ProfileScreenTest.class.getResourceAsStream("/it/unicas/se/affittalo/gui/" + fxmlFile)) {
            assertNotNull(in, fxmlFile + " not found on the classpath");
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
    }

    private static Element byId(Document fxml, String fxId) {
        NodeList all = fxml.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            if (fxId.equals(element.getAttribute("fx:id"))) {
                return element;
            }
        }
        throw new AssertionError("fx:id " + fxId + " not found");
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
