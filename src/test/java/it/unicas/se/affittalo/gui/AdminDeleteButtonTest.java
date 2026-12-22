package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * «Elimina» in the details of a listing, for the administrator (task #213,
 * user story #161).
 *
 * <p>The main window and the details are loaded by the real Navigator, with
 * JavaFX started by Monocle headless. The services are Mockito stubs: the rules
 * of the deletion are already tested in AdminListingDeletionH2Test (task #212).
 * As in DeleteListingScreenTest, the two windows of {@link Forms} are replaced,
 * because showAndWait() would wait for a click that never comes.
 */
@DisplayName("«Elimina» for the administrator in the details of a listing (task #213)")
class AdminDeleteButtonTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private final User laura = user(2L, "Laura", "Bianchi");
    private final User administrator = administrator(9L);
    private final Item tent = item(1L, laura);

    private AuthService auth;
    private ListingService listings;
    private SearchService search;
    private MainController main;
    private Node listView;

    /** The windows opened by the click, in order, as the user reads them. */
    private final List<String> windows = new ArrayList<>();

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            // Another test class started JavaFX in this JVM: it can only start once.
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @BeforeEach
    void prepareServices() throws Exception {
        auth = mock(AuthService.class);
        listings = mock(ListingService.class);
        search = mock(SearchService.class);
        when(search.search(any())).thenReturn(List.of(tent));
        when(search.coverThumbnails(any())).thenReturn(Map.of());
    }

    @Test
    @DisplayName("the administrator sees «Richiedi», «Contatta» and «Elimina» on the listing of another user")
    void administratorSeesDelete() throws Exception {
        openDetails(Optional.of(administrator), tent);

        assertEquals(List.of("Richiedi", "Contatta", "Elimina"), buttonTexts());
        assertTrue(deleteButton().getStyleClass().containsAll(List.of("secondario", "pericolo")));
    }

    @Test
    @DisplayName("a visitor and another user do not see «Elimina»")
    void othersDoNotSeeDelete() throws Exception {
        openDetails(Optional.empty(), tent);
        assertEquals(List.of("Richiedi", "Contatta"), buttonTexts());

        openDetails(Optional.of(user(1L, "Mario", "Rossi")), tent);
        assertEquals(List.of("Richiedi", "Contatta"), buttonTexts());
    }

    @Test
    @DisplayName("nobody sees «Elimina» on their own listing, not even the administrator")
    void ownListing() throws Exception {
        openDetails(Optional.of(laura), tent);
        assertEquals(List.of("Disponibilità"), buttonTexts());

        openDetails(Optional.of(administrator), item(3L, administrator));
        assertEquals(List.of("Disponibilità"), buttonTexts());
    }

    @Test
    @DisplayName("no «Elimina» on a listing already deleted")
    void alreadyDeleted() {
        assertTrue(Navigator.canDeleteAsAdministrator(Optional.of(administrator), tent));
        tent.delete();
        assertFalse(Navigator.canDeleteAsAdministrator(Optional.of(administrator), tent));
    }

    @Test
    @DisplayName("confirmation refused: the service is not called and the page stays as it was")
    void cancelled() throws Exception {
        openDetails(Optional.of(administrator), tent);

        clickDelete(false);

        assertEquals(List.of("Eliminare l'annuncio «Tenda 4 posti»? L'operazione non si può annullare."), windows);
        verify(listings, never()).delete(any());
        assertStillOnDetails();
        assertFalse(formError().isVisible());
    }

    @Test
    @DisplayName("«Annuncio eliminato» only after the answer of the service, then the updated list")
    void deleted() throws Exception {
        openDetails(Optional.of(administrator), tent);
        when(listings.delete(tent)).thenAnswer(call -> {
            // Still saving: only the confirmation has been shown.
            assertEquals(1, windows.size());
            return tent;
        });

        clickDelete(true);

        verify(listings).delete(tent);
        assertEquals(2, windows.size());
        assertTrue(windows.get(1).startsWith("Annuncio eliminato "));
        // Read once when the window opened and once after the deletion.
        verify(search, times(2)).search(any());
        assertSame(listView, centre());
    }

    @Test
    @DisplayName("refused by the service: the text of the exception, the page stays open")
    void refused() throws Exception {
        openDetails(Optional.of(administrator), tent);
        when(listings.delete(tent)).thenThrow(new ListingException(ListingService.NOT_YOUR_LISTING));

        clickDelete(true);

        assertNotDeleted(ListingService.NOT_YOUR_LISTING);
    }

    @Test
    @DisplayName("the save fails: the usual message, the page stays open")
    void databaseDown() throws Exception {
        openDetails(Optional.of(administrator), tent);
        when(listings.delete(tent))
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")));

        clickDelete(true);

        assertNotDeleted(DatabaseUnavailableException.MESSAGE);
    }

    // =================================================================== helpers

    private void assertNotDeleted(String message) throws Exception {
        assertTrue(formError().isVisible());
        assertEquals(message, formError().getText());
        // Only the confirmation: «Annuncio eliminato» has not been shown.
        assertEquals(1, windows.size());
        assertStillOnDetails();
    }

    private void assertStillOnDetails() throws Exception {
        assertNotSame(listView, centre());
        verify(search, times(1)).search(any());
    }

    /** The main window with that user, then the details of the listing, as after a click on its card. */
    private void openDetails(Optional<User> user, Item item) throws Exception {
        when(auth.currentUser()).thenReturn(user);
        when(auth.isLoggedIn()).thenReturn(user.isPresent());
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        PersistenceBootstrap bootstrap = mock(PersistenceBootstrap.class);
        when(bootstrap.databaseDescription()).thenReturn("test");
        when(bootstrap.service(AuthService.class)).thenReturn(auth);
        when(bootstrap.service(ListingService.class)).thenReturn(listings);
        onFx(() -> {
            Navigator navigator = new Navigator(new Stage(), bootstrap);
            main = new MainController(auth, new ItemListController(search, catalog), navigator);
            Scene scene = new Scene(Navigator.load("principale.fxml", main));
            listView = centre();
            ReflectionTestUtils.invokeMethod(main, "showDetails", item);
            // As when the window is drawn: only now does the ScrollPane put its
            // content in the scene, where lookup() finds the buttons.
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return scene;
        });
    }

    /** Clicks «Elimina», answering OK or Cancel; the static mock works only on the thread that creates it. */
    private void clickDelete(boolean answer) throws Exception {
        onFx(() -> {
            try (MockedStatic<Forms> forms = mockStatic(Forms.class, call -> {
                String method = call.getMethod().getName();
                if (!method.equals("confirm") && !method.equals("inform")) {
                    return call.callRealMethod();
                }
                windows.add(call.<String>getArgument(1) + " " + call.<String>getArgument(2));
                if (method.equals("confirm")) {
                    return answer;
                }
                return null;
            })) {
                deleteButton().fire();
            }
            return null;
        });
    }

    private Node centre() {
        StackPane centre = (StackPane) ReflectionTestUtils.getField(main, "listContainer");
        return centre.getChildren().get(0);
    }

    private List<Button> buttons() {
        HBox actionBox = (HBox) centre().lookup("#actionBox");
        List<Button> buttons = new ArrayList<>();
        for (Node action : actionBox.getChildren()) {
            buttons.add((Button) action);
        }
        return buttons;
    }

    private List<String> buttonTexts() {
        List<String> texts = new ArrayList<>();
        for (Button button : buttons()) {
            texts.add(button.getText());
        }
        return texts;
    }

    private Button deleteButton() {
        return buttons().get(2);
    }

    private Label formError() {
        return (Label) centre().lookup("#formError");
    }

    private static User administrator(long id) {
        User user = user(id, "Amministratore", "Affittalo");
        user.setAdministrator(true);
        return user;
    }

    private static User user(long id, String firstName, String lastName) {
        User user = new User(firstName, lastName, firstName.toLowerCase() + "@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Item item(long id, User owner) {
        Item item = new Item("Tenda 4 posti", null, new BigDecimal("12.00"), new BigDecimal("40.00"), owner,
                new Category("Campeggio"), CASSINO);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    /** Runs the code on the JavaFX thread, as the app does, and returns its result. */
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
