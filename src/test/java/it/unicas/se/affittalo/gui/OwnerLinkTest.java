package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.CatalogService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/**
 * Task #184 (user story #157, criteria 1, 8 and 9): the owner's name in the
 * details of a listing opens their public profile, or «Il mio profilo» when the
 * owner is the user logged in. As in the main-window tests of task #172,
 * Navigator is a Mockito mock whose openXxx return a Label, so the test looks
 * only at which node MainController puts in the centre of the window.
 */
@DisplayName("Owner's name in the details → public profile (task #184)")
class OwnerLinkTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private static final User MARIO = user(1L, "Mario", "Rossi");
    private static final User LAURA = user(2L, "Laura", "Bianchi");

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
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("criterion 1: in scheda.fxml the owner's name is a link that hands the owner to the handler")
    void nameIsALink() throws Exception {
        Item tent = item(LAURA, "Tenda 4 posti");
        ItemDetailController controller = new ItemDetailController(tent, List.of());
        AtomicReference<User> clicked = new AtomicReference<>();
        controller.setOnOwnerSelected(item -> clicked.set(item));
        onFx(() -> Navigator.load(ItemDetailController.FXML_FILE, controller));
        Hyperlink owner = (Hyperlink) ReflectionTestUtils.getField(controller, "ownerLabel");

        assertEquals("Laura Bianchi", owner.getText());
        onFx(() -> {
            owner.fire();
            return null;
        });

        assertSame(LAURA, clicked.get());
    }

    @Test
    @DisplayName("criteria 1 and 9: another owner → public profile; «Indietro» → the same details")
    void otherOwnerOpensThePublicProfile() throws Exception {
        Navigator navigator = mock(Navigator.class);
        Label publicProfile = new Label("profilo pubblico");
        when(navigator.openPublicProfile(same(LAURA), any(), any())).thenReturn(publicProfile);
        MainController main = openMainWindow(navigator);
        Label details = new Label("scheda");

        onFx(() -> {
            ownerHandler(navigator).accept(LAURA, details);
            return null;
        });
        assertSame(publicProfile, centre(main));

        ArgumentCaptor<Runnable> back = ArgumentCaptor.forClass(Runnable.class);
        verify(navigator).openPublicProfile(same(LAURA), back.capture(), any());
        onFx(() -> {
            back.getValue().run();
            return null;
        });
        assertSame(details, centre(main));
        verify(navigator, never()).openProfile(any(), any(), any());
    }

    @Test
    @DisplayName("criterion 8: my own name → «Il mio profilo», not the public profile")
    void myNameOpensMyProfile() throws Exception {
        Navigator navigator = mock(Navigator.class);
        Label myProfile = new Label("il mio profilo");
        when(navigator.openProfile(any(), any(), any())).thenReturn(myProfile);
        MainController main = openMainWindow(navigator);

        onFx(() -> {
            ownerHandler(navigator).accept(user(1L, "Mario", "Rossi"), new Label("scheda"));
            return null;
        });

        assertSame(myProfile, centre(main));
        verify(navigator, never()).openPublicProfile(any(), any(), any());
    }

    @Test
    @DisplayName("a listing opened from the public profile goes back to that profile")
    void listingFromThePublicProfile() throws Exception {
        Navigator navigator = mock(Navigator.class);
        when(navigator.openPublicProfile(same(LAURA), any(), any()))
                .thenReturn(new Label("profilo pubblico"), new Label("profilo pubblico di nuovo"));
        Item tent = item(LAURA, "Tenda 4 posti");
        Label tentDetails = new Label("scheda tenda");
        when(navigator.openItemDetail(same(tent), any())).thenReturn(tentDetails);
        MainController main = openMainWindow(navigator);
        onFx(() -> {
            ownerHandler(navigator).accept(LAURA, new Label("scheda di partenza"));
            return null;
        });

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<Item>> openItem = ArgumentCaptor.forClass(Consumer.class);
        verify(navigator).openPublicProfile(same(LAURA), any(), openItem.capture());
        onFx(() -> {
            openItem.getValue().accept(tent);
            return null;
        });
        assertSame(tentDetails, centre(main));

        ArgumentCaptor<Runnable> backToProfile = ArgumentCaptor.forClass(Runnable.class);
        verify(navigator).openItemDetail(same(tent), backToProfile.capture());
        onFx(() -> {
            backToProfile.getValue().run();
            return null;
        });
        assertEquals("profilo pubblico di nuovo", ((Label) centre(main)).getText());
        verify(navigator, times(2)).openPublicProfile(same(LAURA), any(), any());
    }

    private static User user(long id, String firstName, String lastName) {
        User user = new User(firstName, lastName, firstName.toLowerCase() + "@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Item item(User owner, String title) {
        return new Item(title, null, new BigDecimal("12.00"), new BigDecimal("40.00"), owner,
                new Category("Campeggio"), CASSINO);
    }

    @SuppressWarnings("unchecked")
    private static BiConsumer<User, Parent> ownerHandler(Navigator navigator) {
        ArgumentCaptor<BiConsumer<User, Parent>> handler = ArgumentCaptor.forClass(BiConsumer.class);
        verify(navigator).setOnOwnerSelected(handler.capture());
        return handler.getValue();
    }

    /** principale.fxml with Mario logged in, loaded as Navigator.showMain() does. */
    private static MainController openMainWindow(Navigator navigator) throws Exception {
        SearchService search = mock(SearchService.class);
        when(search.search(any())).thenReturn(List.of());
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.categories()).thenReturn(List.of());
        when(catalog.cities()).thenReturn(List.of());
        AuthService nobody = mock(AuthService.class);
        when(nobody.currentUser()).thenReturn(Optional.empty());
        ItemListController itemList = new ItemListController(search, catalog, nobody, item -> { });

        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(MARIO));
        when(auth.isLoggedIn()).thenReturn(true);
        MainController main = new MainController(auth, itemList, navigator);
        onFx(() -> Navigator.load("principale.fxml", main));
        return main;
    }

    private static Node centre(MainController main) {
        StackPane centre = (StackPane) ReflectionTestUtils.getField(main, "listContainer");
        assertEquals(1, centre.getChildren().size());
        return centre.getChildren().get(0);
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
