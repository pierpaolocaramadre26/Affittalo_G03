package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

@DisplayName("«Il mio profilo» (tasks #169 and #172)")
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
            Platform.startup(() -> started.countDown());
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
    @DisplayName("criterion 3 and tasks #176 and #192: «I miei annunci», «Richieste inviate», «Richieste ricevute», «Messaggi», not closable")
    void tabs() throws Exception {
        TabPane tabs = tabs(open(listingsReturning(List.of())));

        List<String> titles = new ArrayList<>();
        for (Tab tab : tabs.getTabs()) {
            titles.add(tab.getText());
        }
        assertEquals(List.of("I miei annunci", "Richieste inviate", "Richieste ricevute", "Messaggi"), titles);
        assertEquals(TabPane.TabClosingPolicy.UNAVAILABLE, tabs.getTabClosingPolicy());
        assertSame(tabs.getTabs().get(0), tabs.getSelectionModel().getSelectedItem());
    }

    @Test
    @DisplayName("criterion 4: one card per listing with title, price per day and publication date, in the order of the service")
    void myListings() throws Exception {
        Item ladder = item(2L, "Scala", "5.00", LocalDateTime.of(2026, 12, 1, 10, 0));
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        List<ItemCard> cards = cards(open(listingsReturning(List.of(ladder, drill))));

        //Le stesse schede con miniatura di «Annunci attivi», nell'ordine del servizio
        assertEquals(2, cards.size());
        assertSame(ladder, cards.get(0).getItem());
        assertSame(drill, cards.get(1).getItem());
        assertEquals(List.of("Scala", ItemCard.formatPricePerDay(new BigDecimal("5.00")), "Cassino (FR)",
                "Pubblicato il 01/12/2026"), texts(cards.get(0)));
        assertEquals(List.of("Trapano", ItemCard.formatPricePerDay(new BigDecimal("8.50")), "Cassino (FR)",
                "Pubblicato il 03/11/2026"), texts(cards.get(1)));
    }

    @Test
    @DisplayName("criterion 5: a double click on a card opens that listing; a single click only selects it")
    void doubleClickOpensTheListing() throws Exception {
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        AtomicReference<Item> opened = new AtomicReference<>();
        Parent view = open(listingsReturning(List.of(drill)), () -> { }, item -> opened.set(item));
        ItemCard card = cards(view).get(0);
        Button edit = (Button) ((Parent) tabs(view).getTabs().get(0).getContent()).lookup("#editButton");
        assertTrue(edit.isDisabled());

        //Un clic: la scheda è selezionata (bordo colorato) e «Modifica» si attiva
        onFx(() -> {
            card.fireEvent(click(1));
            return null;
        });
        assertNull(opened.get());
        assertTrue(card.getStyleClass().contains(ProfileController.SELECTED_STYLE));
        assertFalse(edit.isDisabled());

        //Doppio clic: si apre l'annuncio
        onFx(() -> {
            card.fireEvent(click(2));
            return null;
        });
        assertSame(drill, opened.get());
    }

    @Test
    @DisplayName("«Disponibilità» is enabled only with a card selected and opens the periods of that listing")
    void availabilityButton() throws Exception {
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        Item tent = item(2L, "Tenda", "12.00", LocalDateTime.of(2026, 11, 2, 9, 30));
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario()));
        ProfileController controller = new ProfileController(auth, listingsReturning(List.of(drill, tent)));
        AtomicReference<Item> opened = new AtomicReference<>();
        controller.setOnOpenAvailability(item -> opened.set(item));
        Parent view = onFx(() -> Navigator.load(ProfileController.FXML_FILE, controller));

        Button availability = (Button) ((Parent) tabs(view).getTabs().get(0).getContent())
                .lookup("#availabilityButton");
        assertEquals(ItemListController.AVAILABILITY_BUTTON, availability.getText());
        assertTrue(availability.isDisabled(), "nothing selected yet");

        onFx(() -> {
            cards(view).get(1).fireEvent(click(1));
            return null;
        });
        assertFalse(availability.isDisabled());
        assertNull(opened.get());

        onFx(() -> {
            availability.fire();
            return null;
        });
        assertSame(tent, opened.get());
    }

    @Test
    @DisplayName("criterion 6: no listing → «Non hai ancora pubblicato annunci»")
    void emptyMessage() throws Exception {
        Parent view = open(listingsReturning(List.of()));

        assertTrue(cards(view).isEmpty());
        assertTrue(emptyLabel(view).isVisible());
        assertEquals("Non hai ancora pubblicato annunci", emptyLabel(view).getText());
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
    @DisplayName("database not reachable: the usual message and no card")
    void databaseDown() throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.myListings())
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));
        Parent view = open(listings);

        Label error = label(view, "formError");
        assertTrue(error.isVisible());
        assertEquals(DatabaseUnavailableException.MESSAGE, error.getText());
        assertTrue(cards(view).isEmpty());
        assertFalse(emptyLabel(view).isVisible());
    }

    @Test
    @DisplayName("nobody logged in: no crash, empty header, no card, no error message")
    void nobodyLoggedIn() throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.empty());
        ListingService listings = mock(ListingService.class);
        when(listings.myListings()).thenThrow(new NotLoggedInException());
        Parent view = open(auth, listings, () -> { }, item -> { });

        assertEquals("", label(view, "nameLabel").getText());
        assertFalse(label(view, "memberSinceLabel").isVisible());
        assertFalse(label(view, "formError").isVisible());
        assertTrue(cards(view).isEmpty());
    }

    // ============================================ the main window (task #172)
    //
    // The tests above open profilo.fxml alone. The ones below open the whole
    // main window (principale.fxml with a real MainController) and check the
    // way in and the way out: the click on the name in the top bar
    // (criterion 1), «Torna all'elenco» with the filters kept (criterion 9)
    // and the double click that goes from the profile to the details of a
    // listing (criterion 5). Navigator is a Mockito mock: every openXxx just
    // returns a Label, so the test only looks at which node MainController
    // puts in the centre of the window.

    @Test
    @DisplayName("criteria 1 and 9: a click on the name shows the profile; «Torna all'elenco» the same list, filters kept")
    void fromTheNameToTheProfileAndBack() throws Exception {
        Navigator navigator = mock(Navigator.class);
        Label profile = new Label("profilo");
        when(navigator.openProfile(any(), any(), any())).thenReturn(profile);
        ItemListController itemList = itemList();
        MainController main = openMainWindow(navigator, itemList);
        Hyperlink name = (Hyperlink) ReflectionTestUtils.getField(main, "userName");

        // The name of the user logged in, shown in the top bar.
        assertEquals("Mario Rossi", name.getText());
        assertTrue(name.isVisible());

        // A filter chosen in the list before going to the profile.
        TextField keyword = (TextField) ReflectionTestUtils.getField(itemList, "keywordField");
        onFx(() -> {
            keyword.setText("trapano");
            return null;
        });
        Node list = centre(main);

        // Criterion 1: the click on the name puts the profile in the centre.
        onFx(() -> {
            name.fire();
            return null;
        });
        assertSame(profile, centre(main));

        // Criterion 9: «Torna all'elenco» runs the Runnable given to openProfile.
        // It must put back the very same list node, so the keyword is still there.
        ArgumentCaptor<Runnable> backToList = ArgumentCaptor.forClass(Runnable.class);
        verify(navigator).openProfile(backToList.capture(), any(), any());
        onFx(() -> {
            backToList.getValue().run();
            return null;
        });
        assertSame(list, centre(main));
        assertEquals("trapano", keyword.getText());
    }

    @Test
    @DisplayName("criterion 5: a listing picked in the profile opens its details; their back button returns to the profile")
    void fromTheProfileToTheDetails() throws Exception {
        Navigator navigator = mock(Navigator.class);
        Label profile = new Label("profilo");
        Label details = new Label("scheda");
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        when(navigator.openProfile(any(), any(), any())).thenReturn(profile);
        when(navigator.openItemDetail(same(drill), any())).thenReturn(details);
        MainController main = openMainWindow(navigator, itemList());
        Hyperlink name = (Hyperlink) ReflectionTestUtils.getField(main, "userName");
        onFx(() -> {
            name.fire();
            return null;
        });

        // The double click in the table calls the Consumer given to openProfile
        // (see doubleClickOpensTheListing): here it is called directly.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<Item>> openItem = ArgumentCaptor.forClass(Consumer.class);
        verify(navigator).openProfile(any(), openItem.capture(), any());
        onFx(() -> {
            openItem.getValue().accept(drill);
            return null;
        });
        assertSame(details, centre(main));

        // The back button of the details opens the profile again.
        ArgumentCaptor<Runnable> back = ArgumentCaptor.forClass(Runnable.class);
        verify(navigator).openItemDetail(same(drill), back.capture());
        onFx(() -> {
            back.getValue().run();
            return null;
        });
        verify(navigator, times(2)).openProfile(any(), any(), any());
        assertSame(profile, centre(main));
    }

    @Test
    @DisplayName("task #182: a listing deleted in the profile leaves the main list at once, filters kept")
    void deletedListingLeavesTheMainList() throws Exception {
        Item drill = item(1L, "Trapano", "8.50", LocalDateTime.of(2026, 11, 3, 9, 30));
        Item ladder = item(2L, "Scala", "5.00", LocalDateTime.of(2026, 12, 1, 10, 0));
        SearchService search = mock(SearchService.class);
        when(search.search(any())).thenReturn(List.of(ladder, drill));
        Navigator navigator = mock(Navigator.class);
        when(navigator.openProfile(any(), any(), any())).thenReturn(new Label("profilo"));
        ItemListController itemList = itemList(search);
        MainController main = openMainWindow(navigator, itemList);
        TextField keyword = (TextField) ReflectionTestUtils.getField(itemList, "keywordField");
        Pane cards = (Pane) ReflectionTestUtils.getField(itemList, "cardPane");
        Hyperlink name = (Hyperlink) ReflectionTestUtils.getField(main, "userName");
        onFx(() -> {
            keyword.setText("a");
            name.fire();
            return null;
        });
        assertEquals(2, cards.getChildren().size());

        // The profile runs the third argument of openProfile after the deletion.
        ArgumentCaptor<Runnable> deleted = ArgumentCaptor.forClass(Runnable.class);
        verify(navigator).openProfile(any(), any(), deleted.capture());
        when(search.search(any())).thenReturn(List.of(ladder));
        onFx(() -> {
            deleted.getValue().run();
            return null;
        });

        assertEquals(1, cards.getChildren().size());
        assertEquals("a", keyword.getText());
    }

    @Test
    @DisplayName("task #171, criterion 7: the tab «Richieste inviate» holds richieste.fxml with its table and «Paga»")
    void sentRequestsInTheTab() throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario()));
        ProfileController profileController = new ProfileController(auth, listingsReturning(List.of()));
        Parent profile = onFx(() -> Navigator.load(ProfileController.FXML_FILE, profileController));

        Item ladder = item(2L, "Scala", "5.00", LocalDateTime.of(2026, 12, 1, 10, 0));
        Booking sent = new Booking(ladder, mario(), LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21));
        BookingService bookings = mock(BookingService.class);
        when(bookings.myBookings()).thenReturn(List.of(sent));
        Parent requests = onFx(() -> {
            Parent view = Navigator.load(MyRequestsController.FXML_FILE,
                    new MyRequestsController(bookings, mock(ReviewService.class)));
            profileController.showSentRequests(view);
            return view;
        });

        Tab tab = tabs(profile).getTabs().get(1);
        assertEquals("Richieste inviate", tab.getText());
        VBox box = (VBox) tab.getContent();
        assertEquals(List.of(requests), box.getChildrenUnmodifiable());
        @SuppressWarnings("unchecked")
        TableView<Booking> table = (TableView<Booking>) requests.lookup("#requestTable");
        assertEquals(List.of(sent), table.getItems());
        assertEquals("Paga", ((Button) requests.lookup("#payButton")).getText());
        assertNull(requests.lookup(".titolo-pagina"));
    }

    //«Le mie recensioni»: voto medio e recensioni in un'area che scorre ad altezza fissa
    @Test
    @DisplayName("«Le mie recensioni»: average line and one box per review, inside a fixed-height scroll area")
    void myReviews() throws Exception {
        User mario = mario();
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        ReviewService reviews = mock(ReviewService.class);
        when(reviews.ratingLineOf(mario)).thenReturn("4,5 ★ (2 recensioni)");
        List<Review> two = List.of(review(5, "Tutto perfetto"), review(4, null));
        when(reviews.reviewsOf(mario)).thenReturn(two);

        Parent view = openWithReviews(auth, reviews);

        assertEquals("Le mie recensioni", ((Label) view.lookup(".etichetta")).getText());
        assertEquals("4,5 ★ (2 recensioni)", label(view, "ratingLabel").getText());
        ScrollPane scroll = (ScrollPane) view.lookup("#reviewScroll");
        VBox list = (VBox) scroll.getContent();
        assertEquals(2, list.getChildren().size());
        assertEquals("★★★★★ · Laura Bianchi · 12/12/2026",
                ((Label) ((VBox) list.getChildren().get(0)).getChildren().get(0)).getText());
        assertTrue(scroll.isVisible());
        //Altezza fissa: non cresce con il numero delle recensioni
        assertEquals(120, scroll.getMaxHeight());
        assertEquals(120, scroll.getMinHeight());
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());
        //La sezione sta sotto il nome, nella stessa scheda, e prima delle schede
        //(dalla task #223 il nome è nella riga della foto: nome → VBox → HBox → scheda)
        assertSame(label(view, "nameLabel").getParent().getParent().getParent(), scroll.getParent());
        assertEquals(1, view.getChildrenUnmodifiable().indexOf(scroll.getParent()));
        assertEquals(2, view.getChildrenUnmodifiable().indexOf(tabs(view).getParent()));
    }

    @Test
    @DisplayName("«Le mie recensioni»: «Nessuna recensione» and no scroll area; database down → red message")
    void noReviewsAndDatabaseDown() throws Exception {
        User mario = mario();
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        ReviewService none = mock(ReviewService.class);
        when(none.ratingLineOf(mario)).thenReturn(ReviewService.NO_REVIEWS);
        when(none.reviewsOf(mario)).thenReturn(List.of());

        Parent empty = openWithReviews(auth, none);

        assertEquals("Nessuna recensione", label(empty, "ratingLabel").getText());
        assertFalse(empty.lookup("#reviewScroll").isVisible());

        ReviewService down = mock(ReviewService.class);
        when(down.ratingLineOf(mario)).thenThrow(
                new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));

        Parent failed = openWithReviews(auth, down);

        assertTrue(label(failed, "reviewError").isVisible());
        assertFalse(label(failed, "reviewError").getText().isBlank());
        assertFalse(failed.lookup("#reviewScroll").isVisible());
        assertEquals("Mario Rossi", label(failed, "nameLabel").getText());
    }

    // =================================================================== helpers

    private static Parent openWithReviews(AuthService auth, ReviewService reviews) throws Exception {
        ProfileController controller = new ProfileController(auth, listingsReturning(List.of()));
        return onFx(() -> {
            Parent view = Navigator.load(ProfileController.FXML_FILE, controller);
            controller.showMyReviews(reviews);
            return view;
        });
    }

    private static Review review(int rating, String comment) {
        User laura = new User("Laura", "Bianchi", "laura.bianchi@example.com", "x".repeat(60), CASSINO);
        Review review = mock(Review.class);
        when(review.getRating()).thenReturn(rating);
        when(review.getAuthor()).thenReturn(laura);
        when(review.getComment()).thenReturn(comment);
        when(review.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 12, 12, 20, 0));
        return review;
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

    /**
     * The list of listings with services that return nothing: no listing, no
     * category, no city. It is only there because MainController puts it in
     * the centre at start-up.
     */
    private static ItemListController itemList() throws Exception {
        SearchService search = mock(SearchService.class);
        when(search.search(any())).thenReturn(List.of());
        return itemList(search);
    }

    private static ItemListController itemList(SearchService search) throws Exception {
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        AuthService nobody = mock(AuthService.class);
        when(nobody.currentUser()).thenReturn(Optional.empty());
        return new ItemListController(search, catalog, nobody, item -> { });
    }

    /** principale.fxml with Mario logged in, loaded as Navigator.showMain() does. */
    private static MainController openMainWindow(Navigator navigator, ItemListController itemList) throws Exception {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(mario()));
        when(auth.isLoggedIn()).thenReturn(true);
        MainController main = new MainController(auth, itemList, navigator);
        onFx(() -> Navigator.load("principale.fxml", main));
        return main;
    }

    /** The only node in the centre of the main window (list, profile or details). */
    private static Node centre(MainController main) {
        StackPane centre = (StackPane) ReflectionTestUtils.getField(main, "listContainer");
        assertEquals(1, centre.getChildren().size());
        return centre.getChildren().get(0);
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

    /** The cards of «I miei annunci»: tab → ScrollPane → StackPane → FlowPane. */
    private static List<ItemCard> cards(Parent view) {
        VBox tab = (VBox) tabs(view).getTabs().get(0).getContent();
        ScrollPane scroll = (ScrollPane) tab.getChildren().get(0);
        Pane pane = (Pane) ((StackPane) scroll.getContent()).getChildren().get(0);
        List<ItemCard> cards = new ArrayList<>();
        for (Node node : pane.getChildren()) {
            cards.add((ItemCard) node);
        }
        return cards;
    }

    /** «Non hai ancora pubblicato annunci», next to the cards in the StackPane. */
    private static Label emptyLabel(Parent view) {
        VBox tab = (VBox) tabs(view).getTabs().get(0).getContent();
        ScrollPane scroll = (ScrollPane) tab.getChildren().get(0);
        return (Label) ((StackPane) scroll.getContent()).getChildren().get(1);
    }

    /** The texts written on a card, from top to bottom. */
    private static List<String> texts(ItemCard card) {
        List<String> texts = new ArrayList<>();
        for (Node node : ((VBox) card.getChildren().get(1)).getChildren()) {
            texts.add(((Label) node).getText());
        }
        return texts;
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
