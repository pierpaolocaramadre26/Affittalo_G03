package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Task #191: the list of chats and the read messages (user story #153) on a
 * real H2 database, through the service and the queries of the repository.
 * Every message is really committed ({@code NOT_SUPPORTED}), as in
 * {@link MessageRulesH2Test}. Laura is the logged-in user.
 */
@DataJpaTest
@Import({ MessageService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("List of chats and read messages on H2 (task #191)")
class ChatListH2Test {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";
    private static final LocalDateTime NINE = LocalDateTime.of(2026, 12, 14, 9, 0);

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
    @DisplayName("three messages with the same user, in both directions: one row, with the last message and its date")
    void oneRowForEachUser() throws Exception {
        // Saved out of order, on purpose: the last message is the one with the latest date, not the highest id.
        messages.save(new Message(mario, laura, "3. Perfetto, a domani", NINE.plusMinutes(20)));
        messages.save(new Message(mario, laura, "1. Ciao, il trapano è libero?", NINE));
        messages.save(new Message(laura, mario, "2. Sì, passa domani", NINE.plusMinutes(10)));

        List<ChatSummary> chats = messageService.myChats();

        assertEquals(1, chats.size());
        assertEquals(mario.getId(), chats.get(0).other().getId());
        assertEquals("3. Perfetto, a domani", chats.get(0).lastMessage());
        assertEquals(NINE.plusMinutes(20), chats.get(0).lastSentAt());
    }

    @Test
    @DisplayName("two messages with the same date: still one row, with the last one saved")
    void sameDateOneRow() throws Exception {
        messages.save(new Message(mario, laura, "primo", NINE));
        messages.save(new Message(laura, mario, "secondo", NINE));

        assertEquals(List.of("secondo"), lastMessages());
    }

    @Test
    @DisplayName("the chats are in order of last message, and a new message moves its chat to the top")
    void orderedByLastMessage() throws Exception {
        messages.save(new Message(mario, laura, "Mario, 9:00", NINE));
        messages.save(new Message(paolo, laura, "Paolo, 9:10", NINE.plusMinutes(10)));
        assertEquals(List.of("Paolo, 9:10", "Mario, 9:00"), lastMessages());

        messages.save(new Message(laura, mario, "a Mario, 9:20", NINE.plusMinutes(20)));
        assertEquals(List.of("a Mario, 9:20", "Paolo, 9:10"), lastMessages());
    }

    @Test
    @DisplayName("only the messages received count as unread, each in its own chat")
    void unreadOnlyReceived() throws Exception {
        messages.save(new Message(mario, laura, "ricevuto 1", NINE));
        messages.save(new Message(mario, laura, "ricevuto 2", NINE.plusMinutes(1)));
        messages.save(new Message(laura, mario, "inviato", NINE.plusMinutes(2)));
        messages.save(new Message(laura, paolo, "solo inviato", NINE.plusMinutes(3)));

        assertEquals(0, unreadFrom(paolo));
        assertEquals(2, unreadFrom(mario));
    }

    @Test
    @DisplayName("after markAsRead the count is 0, and the other chats do not change")
    void markAsReadClearsTheCount() throws Exception {
        messages.save(new Message(mario, laura, "Mario 1", NINE));
        messages.save(new Message(mario, laura, "Mario 2", NINE.plusMinutes(1)));
        messages.save(new Message(paolo, laura, "Paolo", NINE.plusMinutes(2)));

        messageService.markAsRead(mario);

        assertEquals(0, unreadFrom(mario));
        assertEquals(1, unreadFrom(paolo));
    }

    @Test
    @DisplayName("markAsRead does not touch the messages sent: they stay unread for the other user")
    void markAsReadOnlyReceived() throws Exception {
        messages.save(new Message(mario, laura, "ricevuto", NINE));
        messages.save(new Message(laura, mario, "inviato", NINE.plusMinutes(1)));

        messageService.markAsRead(mario);

        auth.signIn(mario);
        assertEquals(1, unreadFrom(laura));
    }

    @Test
    @DisplayName("a message received after markAsRead counts again")
    void newMessageCountsAgain() throws Exception {
        messages.save(new Message(mario, laura, "già letto", NINE));
        messageService.markAsRead(mario);

        messages.save(new Message(mario, laura, "nuovo", NINE.plusMinutes(1)));

        assertEquals(1, unreadFrom(mario));
    }

    @Test
    @DisplayName("the messages between two other users are not in the list; with no messages the list is empty")
    void onlyMyChats() throws Exception {
        messages.save(new Message(mario, paolo, "Mario a Paolo", NINE));

        assertTrue(messageService.myChats().isEmpty());
    }

    @Test
    @DisplayName("a message of 1000 characters is cut to 50 and «…» in the list, and stays whole in the chat")
    void longMessageCut() throws Exception {
        messages.save(new Message(mario, laura, "è".repeat(1000), NINE));

        assertEquals(List.of("è".repeat(50) + "…"), lastMessages());
        assertEquals("è".repeat(1000), messageService.conversationWith(mario).get(0).getText());
    }

    private List<String> lastMessages() throws Exception {
        List<String> texts = new ArrayList<>();
        for (ChatSummary chat : messageService.myChats()) {
            texts.add(chat.lastMessage());
        }
        return texts;
    }

    private long unreadFrom(User other) throws Exception {
        for (ChatSummary chat : messageService.myChats()) {
            if (chat.other().getId().equals(other.getId())) {
                return chat.unread();
            }
        }
        throw new AssertionError("No chat with " + other);
    }
}
