package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.ChatSummary;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.MessageService;
import it.unicas.se.affittalo.service.ReviewService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

/**
 * The tab «Messaggi» (task #192, user story #153), loaded from messaggi.fxml
 * as the app does, with JavaFX started without windows (Monocle) and
 * MessageService replaced by a Mockito mock. Mario is the user logged in.
 */
@DisplayName("«Messaggi» (task #192)")
class MyChatsScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private static final User MARIO = user(1L, "Mario", "Rossi", "mario.rossi@example.com");
    private static final User LAURA = user(2L, "Laura", "Bianchi", "laura.bianchi@example.com");
    private static final User LUCA = user(3L, "Luca", "Colombo", "luca.colombo@example.com");

    // As long as the service can return it: 50 characters and «…».
    private static final ChatSummary UNREAD = new ChatSummary(LAURA, "M".repeat(50) + "…",
            LocalDateTime.of(2026, 12, 14, 9, 5), 2);
    private static final ChatSummary READ = new ChatSummary(LUCA, "A domani",
            LocalDateTime.of(2026, 12, 13, 18, 30), 0);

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
    @DisplayName("criteria 1, 2 and 3: name with «(n)», last message and date, in the order of the service")
    void columns() throws Exception {
        TableView<ChatSummary> table = table(screen(service(List.of(UNREAD, READ))));

        assertEquals(List.of("Utente", "Ultimo messaggio", "Data"),
                columnTitles(table));
        assertEquals(List.of("Laura Bianchi (2)", "M".repeat(50) + "…", "14/12/2026 09:05"), row(table, 0));
        assertEquals(List.of("Luca Colombo", "A domani", "13/12/2026 18:30"), row(table, 1));
    }

    @Test
    @DisplayName("criterion 2: a message of more than one line stays on one line in the table")
    void messageOnOneLine() {
        assertEquals("Ciao, è libero?", MyChatsController.onOneLine("Ciao,\nè libero?"));
    }

    @Test
    @DisplayName("criterion 3: only the rows with unread messages are drawn in bold, and their text is not cut")
    void unreadInBold() throws Exception {
        MyChatsController controller = new MyChatsController(service(List.of(UNREAD, READ)));
        onFx(() -> {
            Scene scene = new Scene(Navigator.load(MyChatsController.FXML_FILE, controller), 800, 400);
            scene.getStylesheets().add(Navigator.styleSheet());
            Stage window = new Stage();
            window.setScene(scene);
            window.show();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            int checked = 0;
            for (Node node : table(controller).lookupAll(".table-cell")) {
                if (node instanceof TableCell<?, ?> cell && !cell.isEmpty()) {
                    boolean bold = cell.getFont().getStyle().contains("Bold");
                    assertEquals(cell.getTableRow().getItem() == UNREAD, bold, cell.getText());
                    assertTrue(cell.getWidth() >= cell.prefWidth(-1), "cut: " + cell.getText());
                    checked++;
                }
            }
            window.close();
            assertEquals(6, checked);
            return null;
        });
    }

    @Test
    @DisplayName("criterion 4: a double click opens the chat with that user; a single click or an empty row does nothing")
    void doubleClickOpensTheChat() throws Exception {
        MyChatsController controller = screen(service(List.of(UNREAD, READ)));
        AtomicReference<User> opened = new AtomicReference<>();
        controller.setOnOpenChat(item -> opened.set(item));

        onFx(() -> {
            rowAt(controller, 1).fireEvent(click(1));
            rowAt(controller, 5).fireEvent(click(2));
            return null;
        });
        assertNull(opened.get());

        onFx(() -> {
            rowAt(controller, 1).fireEvent(click(2));
            return null;
        });
        assertSame(LUCA, opened.get());
    }

    @Test
    @DisplayName("criterion 6: no chat → «Non hai ancora messaggi»")
    void emptyMessage() throws Exception {
        TableView<ChatSummary> table = table(screen(service(List.of())));

        assertTrue(table.getItems().isEmpty());
        assertEquals("Non hai ancora messaggi", ((Label) table.getPlaceholder()).getText());
    }

    @Test
    @DisplayName("database not reachable: the usual message and an empty table, gone at the next reload")
    void databaseDown() throws Exception {
        MessageService service = mock(MessageService.class);
        when(service.myChats())
                .thenThrow(new DatabaseUnavailableException(new DataAccessResourceFailureException("down")))
                .thenReturn(List.of(READ));
        MyChatsController controller = screen(service);
        Label error = (Label) ReflectionTestUtils.getField(controller, "formError");

        assertTrue(error.isVisible());
        assertEquals(DatabaseUnavailableException.MESSAGE, error.getText());
        assertTrue(table(controller).getItems().isEmpty());

        onFx(() -> {
            controller.reload();
            return null;
        });
        assertFalse(error.isVisible());
        assertEquals(List.of(READ), table(controller).getItems());
    }

    @Test
    @DisplayName("nobody logged in (a chat closed after the logout): empty table, no error message")
    void nobodyLoggedIn() throws Exception {
        MessageService service = mock(MessageService.class);
        when(service.myChats()).thenThrow(new NotLoggedInException());
        MyChatsController controller = screen(service);

        assertTrue(table(controller).getItems().isEmpty());
        assertFalse(((Label) ReflectionTestUtils.getField(controller, "formError")).isVisible());
    }

    /**
     * The real Navigator, with the services replaced by mocks: the profile,
     * the double click, the chat window and the list read again at its closing.
     */
    @Test
    @DisplayName("criteria 4 and 5: from the tab to the chat, read when opened; the list is updated when the chat is closed")
    void fromTheProfileToTheChat() throws Exception {
        ChatSummary nowRead = new ChatSummary(LAURA, UNREAD.lastMessage(), UNREAD.lastSentAt(), 0);
        MessageService service = mock(MessageService.class);
        when(service.myChats()).thenReturn(List.of(UNREAD), List.of(nowRead));
        when(service.conversationWith(LAURA)).thenReturn(List.of());
        PersistenceBootstrap bootstrap = bootstrap(service);

        onFx(() -> {
            Stage main = new Stage();
            Navigator navigator = new Navigator(main, bootstrap);
            TableView<ChatSummary> table = chatsIn(navigator.openProfile(() -> { }, item -> { }, () -> { }));
            assertEquals(List.of(UNREAD), table.getItems());

            rowAt(table, 0).fireEvent(click(2));
            verify(service).markAsRead(LAURA);
            openChat(navigator).close();

            assertEquals(List.of(nowRead), table.getItems());
            return null;
        });
    }

    @Test
    @DisplayName("criterion 4: a chat already open is not opened twice, and its closing updates the list that asked for it")
    void chatAlreadyOpen() throws Exception {
        MessageService service = service(List.of(UNREAD));
        when(service.conversationWith(LAURA)).thenReturn(List.of());
        PersistenceBootstrap bootstrap = bootstrap(service);

        onFx(() -> {
            Navigator navigator = new Navigator(new Stage(), bootstrap);
            navigator.openChat(LAURA, null);
            Stage chat = openChat(navigator);
            TableView<ChatSummary> table = chatsIn(navigator.openProfile(() -> { }, item -> { }, () -> { }));

            rowAt(table, 0).fireEvent(click(2));
            assertSame(chat, openChat(navigator));
            verify(service, times(1)).myChats();
            chat.close();

            verify(service, times(2)).myChats();
            return null;
        });
    }

    // =================================================================== helpers

    private static User user(long id, String firstName, String lastName, String email) {
        User user = new User(firstName, lastName, email, "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static MessageService service(List<ChatSummary> chats) throws Exception {
        MessageService service = mock(MessageService.class);
        when(service.myChats()).thenReturn(chats);
        return service;
    }

    private static PersistenceBootstrap bootstrap(MessageService service) {
        AuthService auth = mock(AuthService.class);
        when(auth.currentUser()).thenReturn(Optional.of(MARIO));
        when(auth.isLoggedIn()).thenReturn(true);
        PersistenceBootstrap bootstrap = mock(PersistenceBootstrap.class);
        when(bootstrap.service(AuthService.class)).thenReturn(auth);
        when(bootstrap.service(MessageService.class)).thenReturn(service);
        when(bootstrap.service(ListingService.class)).thenReturn(mock(ListingService.class));
        when(bootstrap.service(BookingService.class)).thenReturn(mock(BookingService.class));
        //Il profilo ora legge anche le recensioni (sezione «Le mie recensioni»)
        when(bootstrap.service(ReviewService.class)).thenReturn(mock(ReviewService.class));
        return bootstrap;
    }

    private static MyChatsController screen(MessageService service) throws Exception {
        MyChatsController controller = new MyChatsController(service);
        onFx(() -> Navigator.load(MyChatsController.FXML_FILE, controller));
        return controller;
    }

    @SuppressWarnings("unchecked")
    private static TableView<ChatSummary> table(MyChatsController controller) {
        return (TableView<ChatSummary>) ReflectionTestUtils.getField(controller, "chatTable");
    }

    /** The table inside the tab «Messaggi» of the profile. */
    @SuppressWarnings("unchecked")
    private static TableView<ChatSummary> chatsIn(Parent profile) {
        TabPane tabs = (TabPane) profile.lookup("#profileTabs");
        for (Tab tab : tabs.getTabs()) {
            if (tab.getText().equals("Messaggi")) {
                return (TableView<ChatSummary>) tab.getContent().lookup("#chatTable");
            }
        }
        throw new AssertionError("No «Messaggi» tab");
    }

    /** The only chat window the Navigator has open. */
    private static Stage openChat(Navigator navigator) {
        Map<?, ?> open = (Map<?, ?>) ReflectionTestUtils.getField(navigator, "openChats");
        assertEquals(1, open.size());
        return (Stage) open.values().iterator().next();
    }

    /** The titles of the columns, from left to right. */
    private static List<String> columnTitles(TableView<ChatSummary> table) {
        List<String> titles = new ArrayList<>();
        for (TableColumn<ChatSummary, ?> column : table.getColumns()) {
            titles.add(column.getText());
        }
        return titles;
    }

    private static List<Object> row(TableView<ChatSummary> table, int index) {
        List<Object> cells = new ArrayList<>();
        for (TableColumn<ChatSummary, ?> column : table.getColumns()) {
            cells.add(column.getCellObservableValue(index).getValue());
        }
        return cells;
    }

    private static TableRow<ChatSummary> rowAt(MyChatsController controller, int index) {
        return rowAt(table(controller), index);
    }

    private static TableRow<ChatSummary> rowAt(TableView<ChatSummary> table, int index) {
        TableRow<ChatSummary> row = table.getRowFactory().call(table);
        row.updateTableView(table);
        row.updateIndex(index);
        return row;
    }

    private static MouseEvent click(int count) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, count,
                false, false, false, false, true, false, false, true, false, true, null);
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
