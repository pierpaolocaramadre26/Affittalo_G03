package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.control.Button;

/**
 * «Contatta» (task #189, user story #152, criteria 1, 2 and 3): it behaves like
 * «Richiedi» in the three cases, visitor, owner and other user, in the details
 * of a listing and in the public profile.
 */
@DisplayName("«Contatta» (task #189)")
class ContactButtonTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private static final User LAURA = user(2L, "Laura", "Bianchi");
    private static final Item TENT = new Item("Tenda 4 posti", null, new BigDecimal("12.00"),
            new BigDecimal("40.00"), LAURA, new Category("Campeggio"), CASSINO);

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
    @DisplayName("criteria 1 and 3: a visitor sees «Richiedi» and «Contatta»; «Contatta» runs the contact action")
    void visitor() throws Exception {
        AtomicInteger contacted = new AtomicInteger();
        List<Button> buttons = actions(Optional.empty(), contacted);

        assertEquals(List.of("Richiedi", "Contatta"), texts(buttons));
        onFx(() -> {
            buttons.get(1).fire();
            return null;
        });
        assertEquals(1, contacted.get());
    }

    @Test
    @DisplayName("criterion 1: another user logged in sees «Richiedi» and «Contatta»")
    void otherUser() throws Exception {
        assertEquals(List.of("Richiedi", "Contatta"),
                texts(actions(Optional.of(user(1L, "Mario", "Rossi")), new AtomicInteger())));
    }

    @Test
    @DisplayName("criterion 2: the owner does not see «Contatta» on their own listing, only «Disponibilità»")
    void owner() throws Exception {
        assertEquals(List.of("Disponibilità"),
                texts(actions(Optional.of(user(2L, "Laura", "Bianchi")), new AtomicInteger())));
    }

    @Test
    @DisplayName("isSelf: true only for the user logged in")
    void isSelf() {
        assertTrue(Navigator.isSelf(Optional.of(user(2L, "Laura", "Bianchi")), LAURA));
        assertFalse(Navigator.isSelf(Optional.of(user(1L, "Mario", "Rossi")), LAURA));
        assertFalse(Navigator.isSelf(Optional.empty(), LAURA));
    }

    @Test
    @DisplayName("criterion 3: the text of the invitation window")
    void invitationText() {
        assertEquals("Solo gli utenti registrati possono contattare un proprietario",
                LoginInviteController.CONTACT_MESSAGE);
    }

    @Test
    @DisplayName("criteria 1 and 2: in the public profile «Contatta» is shown only when Navigator gives it an action")
    void publicProfile() throws Exception {
        Button hidden = contactButton(publicProfile(null));
        assertFalse(hidden.isVisible());
        assertFalse(hidden.isManaged());

        AtomicInteger contacted = new AtomicInteger();
        Button shown = contactButton(publicProfile(() -> contacted.incrementAndGet()));
        assertTrue(shown.isVisible());
        assertEquals("Contatta", shown.getText());
        onFx(() -> {
            shown.fire();
            return null;
        });
        assertEquals(1, contacted.get());
    }

    private static List<Button> actions(Optional<User> user, AtomicInteger contacted) throws Exception {
        return onFx(() -> Navigator.detailActions(user, TENT, () -> { }, () -> { }, () -> contacted.incrementAndGet()));
    }

    private static List<String> texts(List<Button> buttons) {
        List<String> texts = new ArrayList<>();
        for (Button button : buttons) {
            texts.add(button.getText());
        }
        return texts;
    }

    private static PublicProfileController publicProfile(Runnable contact) throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.activeListingsOf(LAURA)).thenReturn(List.of());
        SearchService search = mock(SearchService.class);
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        PublicProfileController controller = new PublicProfileController(LAURA, listings, search,
                mock(ReviewService.class));
        controller.setOnContact(contact);
        onFx(() -> Navigator.load(PublicProfileController.FXML_FILE, controller));
        return controller;
    }

    private static Button contactButton(PublicProfileController controller) {
        return (Button) ReflectionTestUtils.getField(controller, "contactButton");
    }

    private static User user(long id, String firstName, String lastName) {
        User user = new User(firstName, lastName, firstName.toLowerCase() + "@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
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
