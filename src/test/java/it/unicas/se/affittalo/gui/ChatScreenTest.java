package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.MessageException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.MessageService;
import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * The chat window (task #188, user story #152), loaded from chat.fxml as the
 * app does, with JavaFX started without windows (Monocle) and MessageService
 * replaced by a Mockito mock. Mario is the user logged in, Laura the other one.
 */
@DisplayName("Chat (task #188)")
class ChatScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private static final User MARIO = user(1L, "Mario", "Rossi", "mario.rossi@example.com");
    private static final User LAURA = user(2L, "Laura", "Bianchi", "laura.bianchi@example.com");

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
    @DisplayName("criterion 6: the messages from the oldest, with sender, «gg/mm/aaaa hh:mm» and text")
    void conversation() throws Exception {
        Message first = message(10L, LAURA, MARIO, "Ciao, è ancora disponibile?", 14, 9, 5);
        Message second = message(11L, MARIO, LAURA, "Sì, da lunedì.", 14, 9, 12);
        MessageService service = service(List.of(first, second));
        ChatController controller = screen(service, null);

        assertEquals("Chat con Laura Bianchi", label(controller, "titleLabel").getText());
        assertEquals(List.of(first, second), list(controller).getItems());
        assertEquals("Laura Bianchi · 14/12/2026 09:05", ChatController.heading(first, LAURA));
        assertEquals("Tu · 14/12/2026 09:12", ChatController.heading(second, LAURA));

        VBox shownFirst = onFx(() -> (VBox) cellAt(controller, 0).getGraphic());
        assertEquals("Laura Bianchi · 14/12/2026 09:05", ((Label) shownFirst.getChildren().get(0)).getText());
        assertEquals("Ciao, è ancora disponibile?", ((Label) shownFirst.getChildren().get(1)).getText());
    }

    @Test
    @DisplayName("opening the chat marks the messages received as read")
    void openingMarksAsRead() throws Exception {
        MessageService service = service(List.of());
        screen(service, null);

        verify(service).markAsRead(LAURA);
    }

    @Test
    @DisplayName("criterion 5: opened from a listing, the field already holds «Ciao, ti scrivo per il tuo annuncio «titolo».»")
    void prefilledFromAListing() throws Exception {
        Item drill = new Item("Trapano a percussione", null, new BigDecimal("8.50"), new BigDecimal("30.00"),
                LAURA, new Category("Fai da te"), CASSINO);

        assertEquals("Ciao, ti scrivo per il tuo annuncio «Trapano a percussione».",
                field(screen(service(List.of()), drill)).getText());
        assertEquals("", field(screen(service(List.of()), null)).getText());
    }

    @Test
    @DisplayName("criterion 9: the message is added only when the service returns it, then the field is emptied")
    void sendSaved() throws Exception {
        MessageService service = service(List.of());
        Message saved = message(20L, MARIO, LAURA, "Posso passare domani?", 14, 23, 50);
        when(service.send(LAURA, "Posso passare domani?")).thenReturn(saved);
        ChatController controller = screen(service, null);
        field(controller).setText("Posso passare domani?");

        assertTrue(onFx(() -> controller.send()));

        assertEquals(List.of(saved), list(controller).getItems());
        assertEquals("", field(controller).getText());
        assertFalse(label(controller, "formError").isVisible());
    }

    @Test
    @DisplayName("criterion 9: not saved → «Messaggio non inviato, riprova», the text stays and nothing is added")
    void sendFailed() throws Exception {
        MessageService service = service(List.of());
        when(service.send(LAURA, "Posso passare domani?")).thenThrow(new MessageException(MessageService.NOT_SENT));
        ChatController controller = screen(service, null);
        field(controller).setText("Posso passare domani?");

        assertFalse(onFx(() -> controller.send()));

        assertShown(label(controller, "formError"), "Messaggio non inviato, riprova");
        assertEquals("Posso passare domani?", field(controller).getText());
        assertTrue(list(controller).getItems().isEmpty());
    }

    @Test
    @DisplayName("criteria 7 and 8: the refusals of the service are shown as they are, the text stays")
    void refusalsOfTheService() throws Exception {
        MessageService service = service(List.of());
        when(service.send(LAURA, "")).thenThrow(new MessageException(MessageService.EMPTY));
        String tooLong = "a".repeat(1001);
        when(service.send(LAURA, tooLong)).thenThrow(new MessageException(MessageService.TOO_LONG));
        ChatController controller = screen(service, null);

        field(controller).setText("");
        assertFalse(onFx(() -> controller.send()));
        assertShown(label(controller, "formError"), "Scrivi un messaggio");

        field(controller).setText(tooLong);
        assertFalse(onFx(() -> controller.send()));
        assertShown(label(controller, "formError"), "Il messaggio supera i 1000 caratteri");
        assertEquals(tooLong, field(controller).getText());
    }

    @Test
    @DisplayName("criterion 10: an update asks only for what came after the last message and adds it once")
    void refreshAddsTheNewMessages() throws Exception {
        Message first = message(10L, LAURA, MARIO, "Ciao", 14, 9, 5);
        MessageService service = service(List.of(first));
        Message reply = message(12L, LAURA, MARIO, "Ci sei?", 14, 9, 30);
        when(service.conversationWith(LAURA, first.getSentAt())).thenReturn(List.of(first, reply));
        ChatController controller = screen(service, null);

        onFx(() -> {
            controller.refresh();
            return null;
        });

        assertEquals(List.of(first, reply), list(controller).getItems());
        verify(service, times(2)).markAsRead(LAURA);
    }

    @Test
    @DisplayName("criterion 10: an update with nothing new changes nothing")
    void refreshWithNothingNew() throws Exception {
        Message first = message(10L, LAURA, MARIO, "Ciao", 14, 9, 5);
        MessageService service = service(List.of(first));
        when(service.conversationWith(LAURA, first.getSentAt())).thenReturn(List.of());
        ChatController controller = screen(service, null);

        onFx(() -> {
            controller.refresh();
            return null;
        });

        assertEquals(List.of(first), list(controller).getItems());
        verify(service, times(1)).markAsRead(LAURA);
    }

    @Test
    @DisplayName("criterion 10: the Timeline runs every 5 seconds until it is stopped")
    void timeline() throws Exception {
        MessageService service = service(List.of());
        ChatController controller = screen(service, null);

        assertEquals(5.0, ChatController.REFRESH_EVERY.toSeconds());
        assertEquals(Animation.INDEFINITE, controller.refreshTimeline().getCycleCount());
        assertEquals(Animation.Status.STOPPED, controller.refreshTimeline().getStatus());

        onFx(() -> {
            controller.startRefreshing();
            return null;
        });
        assertEquals(Animation.Status.RUNNING, controller.refreshTimeline().getStatus());

        onFx(() -> {
            controller.stopRefreshing();
            return null;
        });
        assertEquals(Animation.Status.STOPPED, controller.refreshTimeline().getStatus());
        verify(service, never()).conversationWith(any(), any(LocalDateTime.class));
    }

    private static User user(long id, String firstName, String lastName, String email) {
        User user = new User(firstName, lastName, email, "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Message message(long id, User from, User to, String text, int day, int hour, int minute) {
        Message message = new Message(from, to, text, LocalDateTime.of(2026, 12, day, hour, minute));
        ReflectionTestUtils.setField(message, "id", id);
        return message;
    }

    private static MessageService service(List<Message> conversation) throws Exception {
        MessageService service = mock(MessageService.class);
        when(service.conversationWith(LAURA)).thenReturn(conversation);
        return service;
    }

    private static ChatController screen(MessageService service, Item fromItem) throws Exception {
        ChatController controller = new ChatController(service, LAURA, fromItem);
        onFx(() -> Navigator.load(ChatController.FXML_FILE, controller));
        return controller;
    }

    @SuppressWarnings("unchecked")
    private static ListView<Message> list(ChatController controller) {
        return (ListView<Message>) ReflectionTestUtils.getField(controller, "messageList");
    }

    private static TextArea field(ChatController controller) {
        return (TextArea) ReflectionTestUtils.getField(controller, "messageField");
    }

    private static Label label(ChatController controller, String fxId) {
        return (Label) ReflectionTestUtils.getField(controller, fxId);
    }

    private static ListCell<Message> cellAt(ChatController controller, int index) {
        ListView<Message> list = list(controller);
        ListCell<Message> cell = list.getCellFactory().call(list);
        cell.updateListView(list);
        cell.updateIndex(index);
        return cell;
    }

    private static void assertShown(Label label, String text) {
        assertTrue(label.isVisible(), "«" + text + "» not shown");
        assertEquals(text, label.getText());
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
