package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.MessageException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Task #187: the cases of the task on a real H2 database, through the service
 * and the query of the repository. Every message is really committed
 * ({@code NOT_SUPPORTED}), so what the chat reads is what is in the table.
 */
@DataJpaTest
@Import({ MessageService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Rules of the messages on H2 (task #187)")
class MessageRulesH2Test {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private MessageService messageService;

    @Autowired
    private AuthService auth;

    @Autowired
    private MessageRepository messages;

    @Autowired
    private UserRepository users;

    @Autowired
    private CityRepository cities;

    @Autowired
    private JdbcTemplate jdbc;

    private User mario;
    private User laura;
    private User paolo;

    @BeforeEach
    void setUp() {
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        laura = users.save(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
        paolo = users.save(new User("Paolo", "Verdi", "paolo@example.com", HASH, cassino));
        auth.signIn(laura);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        messages.deleteAll();
        users.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("empty message or of only spaces: «Scrivi un messaggio», no row in the table")
    void emptyRefused() {
        for (String text : new String[] { "", "   ", " \t\n " }) {
            MessageException error = assertThrows(MessageException.class, () -> messageService.send(mario, text));
            assertEquals("Scrivi un messaggio", error.getMessage());
        }
        assertEquals(0, messages.count());
    }

    @Test
    @DisplayName("1000 characters: saved and read back whole from the database")
    void thousandSaved() throws Exception {
        String text = "è".repeat(1000);

        Message sent = messageService.send(mario, text);

        assertNotNull(sent.getId());
        List<Message> chat = messageService.conversationWith(mario);
        assertEquals(1, chat.size());
        assertEquals(text, chat.get(0).getText());
    }

    @Test
    @DisplayName("1001 characters: «Il messaggio supera i 1000 caratteri», no row in the table")
    void thousandAndOneRefused() {
        MessageException error = assertThrows(MessageException.class,
                () -> messageService.send(mario, "a".repeat(1001)));

        assertEquals("Il messaggio supera i 1000 caratteri", error.getMessage());
        assertEquals(0, messages.count());
    }

    @Test
    @DisplayName("1001 characters written straight into the table: the column refuses them too")
    void columnRefusesThousandAndOne() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into messages (sender_id, recipient_id, text, sent_at, is_read) values (?, ?, ?, ?, false)",
                laura.getId(), mario.getId(), "a".repeat(1001), LocalDateTime.now()));
    }

    @Test
    @DisplayName("a text of only spaces written straight into the table: the CHECK refuses it (task #166)")
    void checkRefusesBlankText() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into messages (sender_id, recipient_id, text, sent_at, is_read) values (?, ?, ?, ?, false)",
                laura.getId(), mario.getId(), "   ", LocalDateTime.now()));
    }

    @Test
    @DisplayName("message to oneself: «Non puoi scrivere a te stesso», no row in the table")
    void toOneselfRefused() {
        MessageException error = assertThrows(MessageException.class, () -> messageService.send(laura, "Ciao"));

        assertEquals("Non puoi scrivere a te stesso", error.getMessage());
        assertEquals(0, messages.count());
    }

    @Test
    @DisplayName("message to oneself written straight into the table: the CHECK refuses it")
    void checkRefusesOneself() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into messages (sender_id, recipient_id, text, sent_at, is_read) values (?, ?, ?, ?, false)",
                laura.getId(), laura.getId(), "Ciao", LocalDateTime.now()));
    }

    @Test
    @DisplayName("Laura's chat with Mario and Mario's chat with Laura are the same, in date order")
    void sameChatInDateOrder() throws Exception {
        LocalDateTime nine = LocalDateTime.of(2026, 12, 10, 9, 0);
        // Saved out of order, on purpose: the order must come from the date, not from the id.
        messages.save(new Message(laura, mario, "3. Perfetto, a domani", nine.plusMinutes(20)));
        messages.save(new Message(laura, mario, "1. Ciao, il trapano è libero?", nine));
        messages.save(new Message(mario, laura, "2. Sì, passa domani", nine.plusMinutes(10)));

        List<String> lauraSees = bodies(messageService.conversationWith(mario));
        auth.signIn(mario);
        List<String> marioSees = bodies(messageService.conversationWith(laura));

        List<String> expected = List.of("1. Ciao, il trapano è libero?", "2. Sì, passa domani", "3. Perfetto, a domani");
        assertEquals(expected, lauraSees);
        assertEquals(expected, marioSees);
    }

    @Test
    @DisplayName("messages sent one after the other through the service come back in the order they were sent")
    void sentThroughServiceInOrder() throws Exception {
        messageService.send(mario, "primo");
        auth.signIn(mario);
        messageService.send(laura, "secondo");
        auth.signIn(laura);
        messageService.send(mario, "terzo");

        assertEquals(List.of("primo", "secondo", "terzo"), bodies(messageService.conversationWith(mario)));
    }

    @Test
    @DisplayName("each message keeps its sender, and the chat does not contain messages with other users")
    void onlyThisPair() throws Exception {
        messageService.send(mario, "Laura a Mario");
        messageService.send(paolo, "Laura a Paolo");
        auth.signIn(paolo);
        messageService.send(mario, "Paolo a Mario");

        auth.signIn(laura);
        List<Message> chat = messageService.conversationWith(mario);

        assertEquals(1, chat.size());
        assertEquals("Laura a Mario", chat.get(0).getText());
        assertEquals(laura.getId(), chat.get(0).getSender().getId());
        assertEquals(mario.getId(), chat.get(0).getRecipient().getId());
        assertNotNull(chat.get(0).getSentAt());
    }

    @Test
    @DisplayName("without access: sending and reading give «Solo gli utenti registrati possono contattare un proprietario»")
    void withoutAccess() throws Exception {
        messageService.send(mario, "Ciao");
        auth.logout();

        NotLoggedInException sendError = assertThrows(NotLoggedInException.class,
                () -> messageService.send(mario, "Ciao"));
        NotLoggedInException readError = assertThrows(NotLoggedInException.class,
                () -> messageService.conversationWith(mario));

        assertEquals("Solo gli utenti registrati possono contattare un proprietario", sendError.getMessage());
        assertEquals("Solo gli utenti registrati possono contattare un proprietario", readError.getMessage());
        assertEquals(1, messages.count());
    }

    @Test
    @DisplayName("update: only the messages after the instant, in both directions and from the oldest")
    void newerThanAnInstant() throws Exception {
        LocalDateTime nine = LocalDateTime.of(2026, 12, 10, 9, 0);
        messages.save(new Message(laura, mario, "già letto", nine));
        messages.save(new Message(mario, laura, "nuovo 2", nine.plusSeconds(8)));
        messages.save(new Message(laura, mario, "nuovo 1", nine.plusSeconds(4)));
        messages.save(new Message(paolo, laura, "altra chat", nine.plusSeconds(6)));

        List<String> lauraSees = bodies(messageService.conversationWith(mario, nine));
        auth.signIn(mario);
        List<String> marioSees = bodies(messageService.conversationWith(laura, nine));

        assertEquals(List.of("nuovo 1", "nuovo 2"), lauraSees);
        assertEquals(List.of("nuovo 1", "nuovo 2"), marioSees);
        assertTrue(messageService.conversationWith(laura, nine.plusSeconds(8)).isEmpty());
    }

    @Test
    @DisplayName("a chat with nobody's messages yet is empty, not an error")
    void emptyChat() throws Exception {
        assertTrue(messageService.conversationWith(mario).isEmpty());
    }

    private static List<String> bodies(List<Message> chat) {
        List<String> bodies = new ArrayList<>();
        for (Message message : chat) {
            bodies.add(message.getText());
        }
        return bodies;
    }
}
