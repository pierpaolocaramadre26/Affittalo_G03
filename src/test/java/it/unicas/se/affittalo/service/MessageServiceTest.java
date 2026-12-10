package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.MessageException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.MessageRepository;

/**
 * Task #187: the rules of the messages (user story #152) with a mock
 * repository, one group for each case of the task. The same cases on a real
 * database are in {@link MessageRulesH2Test}.
 *
 * <p>The expected texts are written by hand, copied from the criteria, and
 * not taken from the constants of the service: a typo in the service must
 * make the test fail.
 */
@DisplayName("MessageService: rules of the messages (task #187)")
class MessageServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 18, 30);

    private MessageRepository messages;
    private AuthService auth;
    private MessageService service;

    private User mario;
    private User laura;

    @BeforeEach
    void setUp() {
        messages = mock(MessageRepository.class);
        auth = mock(AuthService.class);
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new MessageService(messages, auth, clock);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);

        when(auth.currentUser()).thenReturn(Optional.of(laura));
        when(messages.saveAndFlush(any(Message.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Nested
    @DisplayName("a valid message")
    class ValidMessage {

        @Test
        @DisplayName("is saved from the logged-in user to the recipient, with the current date")
        void saved() throws Exception {
            Message message = service.send(mario, "Il trapano è ancora libero sabato?");

            assertSame(laura, message.getSender());
            assertSame(mario, message.getRecipient());
            assertEquals("Il trapano è ancora libero sabato?", message.getBody());
            assertEquals(NOW, message.getSentAt());
            verify(messages).saveAndFlush(message);
        }

        @Test
        @DisplayName("spaces at the start and at the end are removed")
        void stripped() throws Exception {
            assertEquals("Ciao", service.send(mario, "  Ciao \n").getBody());
        }

        @Test
        @DisplayName("opened from a listing, the field starts with «Ciao, ti scrivo per il tuo annuncio «titolo».»")
        void firstText() {
            Item drill = new Item("Trapano Bosch", null, new BigDecimal("5"), new BigDecimal("30"), mario,
                    new Category("Fai da te"), mario.getCity());

            assertEquals("Ciao, ti scrivo per il tuo annuncio «Trapano Bosch».", MessageService.firstTextFor(drill));
        }
    }

    @Nested
    @DisplayName("empty message or of only spaces")
    class EmptyMessage {

        @ParameterizedTest(name = "[{index}] \"{0}\"")
        @ValueSource(strings = { "", " ", "     ", "\t", "\n", " \t \n " })
        @DisplayName("is refused with «Scrivi un messaggio» and nothing is saved")
        void refused(String text) {
            MessageException error = assertThrows(MessageException.class, () -> service.send(mario, text));

            assertEquals("Scrivi un messaggio", error.getMessage());
            verify(messages, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("a null text (field never filled) is refused in the same way")
        void nullRefused() {
            MessageException error = assertThrows(MessageException.class, () -> service.send(mario, null));

            assertEquals("Scrivi un messaggio", error.getMessage());
            verify(messages, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("length: 1000 characters accepted, 1001 refused")
    class Length {

        @Test
        @DisplayName("1000 characters are accepted and saved whole")
        void thousandAccepted() throws Exception {
            String text = "a".repeat(1000);

            assertEquals(text, service.send(mario, text).getBody());
        }

        @Test
        @DisplayName("1001 characters are refused with «Il messaggio supera i 1000 caratteri»")
        void thousandAndOneRefused() {
            MessageException error = assertThrows(MessageException.class,
                    () -> service.send(mario, "a".repeat(1001)));

            assertEquals("Il messaggio supera i 1000 caratteri", error.getMessage());
            verify(messages, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("1000 characters with spaces around are accepted: the spaces are not counted")
        void spacesAroundNotCounted() throws Exception {
            assertEquals(1000, service.send(mario, "  " + "a".repeat(1000) + "  ").getBody().length());
        }

        @Test
        @DisplayName("1000 emoji are accepted: each counts as one character")
        void emojiCountAsOne() throws Exception {
            assertEquals(1000, Message.length(service.send(mario, "👍".repeat(1000)).getBody()));
        }

        @Test
        @DisplayName("1001 emoji are refused")
        void thousandAndOneEmojiRefused() {
            MessageException error = assertThrows(MessageException.class,
                    () -> service.send(mario, "👍".repeat(1001)));

            assertEquals("Il messaggio supera i 1000 caratteri", error.getMessage());
        }
    }

    @Nested
    @DisplayName("message to oneself")
    class ToOneself {

        @Test
        @DisplayName("is refused with «Non puoi scrivere a te stesso» and nothing is saved")
        void refused() {
            MessageException error = assertThrows(MessageException.class, () -> service.send(laura, "Ciao"));

            assertEquals("Non puoi scrivere a te stesso", error.getMessage());
            verify(messages, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("is refused even when the recipient is another copy of the same user (same id)")
        void sameIdRefused() {
            User lauraAgain = new User("Laura", "Bianchi", "laura@example.com", "hash", laura.getCity());
            ReflectionTestUtils.setField(lauraAgain, "id", 2L);

            MessageException error = assertThrows(MessageException.class, () -> service.send(lauraAgain, "Ciao"));

            assertEquals("Non puoi scrivere a te stesso", error.getMessage());
        }
    }

    @Nested
    @DisplayName("the chat A-B and B-A")
    class Chat {

        @Test
        @DisplayName("Laura asks the chat with Mario: the repository is asked for (Laura, Mario)")
        void lauraAsks() throws Exception {
            List<Message> chat = List.of(new Message(laura, mario, "Ciao", NOW));
            when(messages.findChat(2L, 1L)).thenReturn(chat);

            assertSame(chat, service.conversationWith(mario));
        }

        @Test
        @DisplayName("Mario asks the chat with Laura: the repository is asked for (Mario, Laura)")
        void marioAsks() throws Exception {
            when(auth.currentUser()).thenReturn(Optional.of(mario));
            List<Message> chat = List.of(new Message(laura, mario, "Ciao", NOW));
            when(messages.findChat(1L, 2L)).thenReturn(chat);

            assertSame(chat, service.conversationWith(laura));
        }

        @Test
        @DisplayName("for the update, only the messages after the given instant are asked")
        void newerOnly() throws Exception {
            List<Message> newer = List.of(new Message(mario, laura, "Sì", NOW.plusSeconds(3)));
            when(messages.findChatAfter(2L, 1L, NOW)).thenReturn(newer);

            assertSame(newer, service.conversationWith(mario, NOW));
            verify(messages, never()).findChat(anyLong(), anyLong());
        }

        @Test
        @DisplayName("with no instant (no message shown yet), the whole conversation is read")
        void noInstantReadsAll() throws Exception {
            List<Message> chat = List.of(new Message(laura, mario, "Ciao", NOW));
            when(messages.findChat(2L, 1L)).thenReturn(chat);

            assertSame(chat, service.conversationWith(mario, null));
        }

        @Test
        @DisplayName("a database that does not answer becomes «Servizio non disponibile, riprova più tardi»")
        void databaseDown() {
            when(messages.findChat(anyLong(), anyLong())).thenThrow(new DataAccessResourceFailureException("down"));

            DatabaseUnavailableException error = assertThrows(DatabaseUnavailableException.class,
                    () -> service.conversationWith(mario));

            assertEquals("Servizio non disponibile, riprova più tardi", error.getMessage());
        }
    }

    @Nested
    @DisplayName("without access")
    class WithoutAccess {

        @BeforeEach
        void nobodyLoggedIn() {
            when(auth.currentUser()).thenReturn(Optional.empty());
        }

        @Test
        @DisplayName("sending gives NotLoggedInException with «Solo gli utenti registrati possono contattare un proprietario»")
        void sendRefused() {
            NotLoggedInException error = assertThrows(NotLoggedInException.class, () -> service.send(mario, "Ciao"));

            assertEquals("Solo gli utenti registrati possono contattare un proprietario", error.getMessage());
            verify(messages, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("opening the chat gives the same error and the database is not read")
        void chatRefused() {
            NotLoggedInException error = assertThrows(NotLoggedInException.class, () -> service.conversationWith(mario));

            assertEquals("Solo gli utenti registrati possono contattare un proprietario", error.getMessage());
            verify(messages, never()).findChat(anyLong(), anyLong());
        }

        @Test
        @DisplayName("asking only the newest messages gives the same error")
        void newerRefused() {
            NotLoggedInException error = assertThrows(NotLoggedInException.class,
                    () -> service.conversationWith(mario, NOW));

            assertEquals("Solo gli utenti registrati possono contattare un proprietario", error.getMessage());
            verify(messages, never()).findChatAfter(anyLong(), anyLong(), any());
        }

        @Test
        @DisplayName("the access error comes first, even with an empty text")
        void accessBeforeText() {
            NotLoggedInException error = assertThrows(NotLoggedInException.class, () -> service.send(mario, ""));

            assertEquals("Solo gli utenti registrati possono contattare un proprietario", error.getMessage());
        }
    }

    @Nested
    @DisplayName("save that fails (criterion 9)")
    class SaveFails {

        @Test
        @DisplayName("a database that does not answer gives «Messaggio non inviato, riprova»")
        void databaseDown() {
            when(messages.saveAndFlush(any(Message.class))).thenThrow(new DataAccessResourceFailureException("down"));

            MessageException error = assertThrows(MessageException.class, () -> service.send(mario, "Ciao"));

            assertEquals("Messaggio non inviato, riprova", error.getMessage());
        }

        @Test
        @DisplayName("a row refused by the database gives the same text")
        void rowRefused() {
            when(messages.saveAndFlush(any(Message.class))).thenThrow(new DataIntegrityViolationException("fk"));

            MessageException error = assertThrows(MessageException.class, () -> service.send(mario, "Ciao"));

            assertEquals("Messaggio non inviato, riprova", error.getMessage());
        }
    }
}
