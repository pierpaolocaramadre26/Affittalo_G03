package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;

@DisplayName("Public profile of an owner (task #183)")
class PublicProfileScreenTest {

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
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criterion 2: name, surname, city and «Iscritto dal gg/mm/aaaa»")
    void header() throws Exception {
        User mario = owner();
        Parent view = open(mario, List.of());

        assertEquals("Mario Rossi", label(view, "nameLabel").getText());
        assertEquals("Cassino (FR)", label(view, "cityLabel").getText());
        assertEquals("Iscritto dal 03/02/2026", label(view, "memberSinceLabel").getText());
    }

    @Test
    @DisplayName("criterion 3: neither the email nor the password is on the screen")
    void noEmail() throws Exception {
        User mario = owner();
        Parent view = open(mario, List.of(item(mario, 1L, "Trapano")));

        // Every text of the screen is read, labels, buttons and links alike
        // (task #185): a link with the owner's address would break the
        // criterion just as a label would.
        for (String text : allTexts(view)) {
            assertFalse(text.contains(mario.getEmail()), "Email shown in «" + text + "»");
            assertFalse(text.contains("@"), "Something like an email shown in «" + text + "»");
            assertFalse(text.contains(mario.getPasswordHash()), "Password shown in «" + text + "»");
        }
    }

    @Test
    @DisplayName("criterion 4: one card per active listing, in the order of the service, with one query for the covers")
    void cardsInOrder() throws Exception {
        User mario = owner();
        List<Item> active = List.of(item(mario, 2L, "Scala"), item(mario, 1L, "Trapano"));
        SearchService search = searchWithoutCovers();
        Parent view = open(mario, listingsReturning(mario, active), search);

        List<Node> cards = cards(view).getChildren();
        assertEquals(2, cards.size());
        assertEquals("Scala", ((ItemCard) cards.get(0)).getItem().getTitle());
        assertEquals("Trapano", ((ItemCard) cards.get(1)).getItem().getTitle());
        assertFalse(label(view, "emptyLabel").isVisible());
        verify(search, times(1)).coverThumbnails(active);
    }

    @Test
    @DisplayName("criterion 5: a double click on a card opens that listing, a single click does nothing")
    void doubleClickOpensTheListing() throws Exception {
        User mario = owner();
        Item drill = item(mario, 1L, "Trapano");
        AtomicReference<Item> opened = new AtomicReference<>();
        Parent view = open(mario, listingsReturning(mario, List.of(drill)), searchWithoutCovers(),
                () -> { }, item -> opened.set(item));
        Node card = cards(view).getChildren().get(0);

        onFx(() -> {
            card.fireEvent(click(1));
            return null;
        });
        assertEquals(null, opened.get());

        onFx(() -> {
            card.fireEvent(click(2));
            return null;
        });
        assertSame(drill, opened.get());
    }

    @Test
    @DisplayName("criterion 6: no active listing → «Nessun annuncio pubblicato»")
    void emptyMessage() throws Exception {
        Parent view = open(owner(), List.of());

        Label empty = label(view, "emptyLabel");
        assertTrue(empty.isVisible());
        assertEquals("Nessun annuncio pubblicato", empty.getText());
        assertTrue(cards(view).getChildren().isEmpty());
    }

    @Test
    @DisplayName("criterion 9: «Indietro» runs the handler that goes back to the listing")
    void backButton() throws Exception {
        User mario = owner();
        AtomicBoolean wentBack = new AtomicBoolean();
        Parent view = open(mario, listingsReturning(mario, List.of()), searchWithoutCovers(),
                () -> wentBack.set(true), item -> { });

        onFx(() -> {
            backButton(view).fire();
            return null;
        });

        assertTrue(wentBack.get());
    }

    @Test
    @DisplayName("database not reachable: the usual message, no card and no «Nessun annuncio pubblicato»")
    void databaseDown() throws Exception {
        User mario = owner();
        ListingService listings = mock(ListingService.class);
        when(listings.activeListingsOf(mario))
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));
        Parent view = open(mario, listings, searchWithoutCovers());

        Label error = label(view, "formError");
        assertTrue(error.isVisible());
        assertEquals(DatabaseUnavailableException.MESSAGE, error.getText());
        assertFalse(label(view, "emptyLabel").isVisible());
        assertTrue(cards(view).getChildren().isEmpty());
    }

    @Test
    @DisplayName("«Annunci attivi»: three cards fill the row, no empty space on the right; all the sections as wide")
    void fullRows() throws Exception {
        User mario = owner();
        List<Item> four = List.of(item(mario, 4L, "Scala"), item(mario, 3L, "Trapano"),
                item(mario, 2L, "Tenda"), item(mario, 1L, "Kayak"));

        // The width of the window at the start, and the smallest one (see Navigator).
        for (double width : new double[] { 1100, 900 }) {
            Parent view = open(mario, four);
            onFx(() -> {
                Scene scene = new Scene(view, width, 660);
                scene.getStylesheets().add(getClass().getResource("stile.css").toExternalForm());
                view.applyCss();
                view.layout();
                return null;
            });
            assertEquals(width, view.getLayoutBounds().getWidth());
            FlowPane pane = cards(view);
            List<Node> cards = pane.getChildren();
            assertEquals(cards.get(0).getLayoutY(), cards.get(2).getLayoutY());
            assertTrue(cards.get(3).getLayoutY() > cards.get(0).getLayoutY());
            assertTrue(cards.get(2).getLayoutX() + ItemCard.WIDTH <= pane.getWidth());
            assertTrue(pane.getWidth() - cards.get(2).getLayoutX() - ItemCard.WIDTH < 10, "Empty space on the right");
            for (Node section : content(view).getChildrenUnmodifiable()) {
                assertEquals(766, section.getLayoutBounds().getWidth(), 1);
            }
        }
    }

    private static User owner() {
        User mario = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(mario, "registeredAt", LocalDateTime.of(2026, 2, 3, 18, 30));
        return mario;
    }

    private static Item item(User owner, long id, String title) {
        Item item = new Item(title, null, new BigDecimal("8.50"), new BigDecimal("20.00"), owner, DIY, CASSINO);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    private static ListingService listingsReturning(User owner, List<Item> active) {
        ListingService listings = mock(ListingService.class);
        when(listings.activeListingsOf(owner)).thenReturn(active);
        return listings;
    }

    private static SearchService searchWithoutCovers() {
        SearchService search = mock(SearchService.class);
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        return search;
    }

    private static Parent open(User owner, List<Item> active) throws Exception {
        return open(owner, listingsReturning(owner, active), searchWithoutCovers());
    }

    private static Parent open(User owner, ListingService listings, SearchService search) throws Exception {
        return open(owner, listings, search, () -> { }, item -> { });
    }

    private static Parent open(User owner, ListingService listings, SearchService search,
                               Runnable back, Consumer<Item> openItem) throws Exception {
        PublicProfileController controller = new PublicProfileController(owner, listings, search,
                mock(ReviewService.class));
        controller.setOnBack(back);
        controller.setOnItemSelected(openItem);
        return onFx(() -> Navigator.load(PublicProfileController.FXML_FILE, controller));
    }

    private static MouseEvent click(int count) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, count,
                false, false, false, false, true, false, false, true, false, true, null);
    }

    private static Parent content(Parent view) {
        return (Parent) ((ScrollPane) view).getContent();
    }

    private static Label label(Parent view, String fxId) {
        return (Label) content(view).lookup("#" + fxId);
    }

    private static FlowPane cards(Parent view) {
        return (FlowPane) content(view).lookup("#cardPane");
    }

    private static Button backButton(Parent view) {
        for (Node node : nodes(content(view))) {
            if (node instanceof Button button && "Indietro".equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("No «Indietro» button");
    }

    private static List<String> allTexts(Parent view) {
        List<String> texts = new ArrayList<>();
        for (Node node : nodes(content(view))) {
            // Labeled is the parent of Label, Button and Hyperlink.
            if (node instanceof Labeled labeled && labeled.getText() != null) {
                texts.add(labeled.getText());
            }
        }
        return texts;
    }

    private static List<Node> nodes(Parent root) {
        List<Node> all = new ArrayList<>();
        for (Node child : root.getChildrenUnmodifiable()) {
            all.add(child);
            if (child instanceof Parent parent) {
                all.addAll(nodes(parent));
            }
        }
        return all;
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
