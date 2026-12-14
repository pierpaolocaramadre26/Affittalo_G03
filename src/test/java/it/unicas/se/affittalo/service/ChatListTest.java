package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.UnreadCount;

/**
 * Task #191: the list of chats and the read messages (user story #153) with a
 * mock repository: what the service does with the rows it receives. The cases
 * that depend on the queries (one row for each user, order, unread count) are
 * on a real database in {@link ChatListH2Test}.
 */
@DisplayName("MessageService: list of chats and read messages (task #191)")
class ChatListTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 18, 30);

    private MessageRepository messages;
    private AuthService auth;
    private MessageService service;

    private User mario;
    private User laura;

    @BeforeEach
    void setUp() {
        messages = mock(MessageRepository.class);
        auth = mock(AuthService.class);
        service = new MessageService(messages, auth);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);

        when(auth.currentUser()).thenReturn(Optional.of(laura));
    }

    @Nested
    @DisplayName("a row of the list")
    class Row {

        @Test
        @DisplayName("has the other user, the last message, its date and the unread messages")
        void received() throws Exception {
            when(messages.findLastOfEachChat(2L)).thenReturn(List.of(new Message(mario, laura, "È libero?", NOW)));
            when(messages.countUnreadBySender(2L)).thenReturn(List.of(new UnreadCount(1L, 3)));

            assertEquals(List.of(new ChatSummary(mario, "È libero?", NOW, 3)), service.myChats());
        }

        @Test
        @DisplayName("when the last message was sent by the logged-in user, the other user is the recipient")
        void sent() throws Exception {
            when(messages.findLastOfEachChat(2L)).thenReturn(List.of(new Message(laura, mario, "Sì, è libero", NOW)));

            ChatSummary chat = service.myChats().get(0);

            assertSame(mario, chat.other());
            assertEquals(0, chat.unread());
        }
    }

    @Nested
    @DisplayName("last message cut to 50 characters")
    class Preview {

        @Test
        @DisplayName("50 characters are shown whole, without «…»")
        void fiftyWhole() throws Exception {
            assertEquals("a".repeat(50), previewOf("a".repeat(50)));
        }

        @Test
        @DisplayName("of 51 characters, only the first 50 are shown, followed by «…»")
        void fiftyOneCut() throws Exception {
            assertEquals("a".repeat(50) + "…", previewOf("a".repeat(50) + "b"));
        }

        @Test
        @DisplayName("an emoji counts as one character and is not cut in half")
        void emojiCountAsOne() throws Exception {
            assertEquals("👍".repeat(50) + "…", previewOf("👍".repeat(51)));
        }

        private String previewOf(String text) throws NotLoggedInException {
            when(messages.findLastOfEachChat(2L)).thenReturn(List.of(new Message(mario, laura, text, NOW)));
            return service.myChats().get(0).lastMessage();
        }
    }

    @Nested
    @DisplayName("markAsRead")
    class MarkAsRead {

        @Test
        @DisplayName("Laura opens the chat with Mario: sender Mario, recipient Laura")
        void senderAndRecipient() throws Exception {
            service.markAsRead(mario);

            verify(messages).markAsRead(1L, 2L);
        }

        @Test
        @DisplayName("a user not saved is a programming error")
        void notSavedRefused() {
            User notSaved = new User("Paolo", "Verdi", "paolo@example.com", "hash", mario.getCity());

            assertThrows(IllegalArgumentException.class, () -> service.markAsRead(notSaved));
            assertThrows(IllegalArgumentException.class, () -> service.markAsRead(null));
            verifyNoInteractions(messages);
        }
    }

    @Test
    @DisplayName("without access both give NotLoggedInException and the database is not touched")
    void withoutAccess() {
        when(auth.currentUser()).thenReturn(Optional.empty());

        assertThrows(NotLoggedInException.class, () -> service.myChats());
        assertThrows(NotLoggedInException.class, () -> service.markAsRead(mario));
        verifyNoInteractions(messages);
    }

    @Test
    @DisplayName("a database that does not answer becomes «Servizio non disponibile, riprova più tardi»")
    void databaseDown() {
        when(messages.findLastOfEachChat(anyLong())).thenThrow(new DataAccessResourceFailureException("down"));
        when(messages.markAsRead(anyLong(), anyLong())).thenThrow(new DataAccessResourceFailureException("down"));

        DatabaseUnavailableException listError = assertThrows(DatabaseUnavailableException.class,
                () -> service.myChats());
        DatabaseUnavailableException readError = assertThrows(DatabaseUnavailableException.class,
                () -> service.markAsRead(mario));

        assertEquals("Servizio non disponibile, riprova più tardi", listError.getMessage());
        assertEquals("Servizio non disponibile, riprova più tardi", readError.getMessage());
    }
}
