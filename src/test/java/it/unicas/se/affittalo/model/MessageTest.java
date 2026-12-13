package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The rules of {@link Message} (task #186), without Spring and without a database.
 * The texts the user reads are tested on the service (task #187).
 */
@DisplayName("Message")
class MessageTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 18, 30);

    private User mario;
    private User laura;

    @BeforeEach
    void setUp() {
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", CASSINO);
        laura = new User("Laura", "Bianchi", "laura@example.com", "hash", CASSINO);
        ReflectionTestUtils.setField(mario, "id", 1L);
        ReflectionTestUtils.setField(laura, "id", 2L);
    }

    @Test
    @DisplayName("keeps sender, recipient, text and date")
    void keepsItsValues() {
        Message message = new Message(laura, mario, "Ciao", NOW);

        assertEquals(laura, message.getSender());
        assertEquals(mario, message.getRecipient());
        assertEquals("Ciao", message.getText());
        assertEquals(NOW, message.getSentAt());
    }

    @Test
    @DisplayName("a new message is unread (task #166)")
    void newMessageIsUnread() {
        assertFalse(new Message(laura, mario, "Ciao", NOW).isRead());
    }

    @Test
    @DisplayName("markAsRead makes it read, and twice changes nothing (task #166)")
    void markAsRead() {
        Message message = new Message(laura, mario, "Ciao", NOW);

        message.markAsRead();
        message.markAsRead();

        assertTrue(message.isRead());
    }

    @Test
    @DisplayName("1000 characters are accepted, 1001 are refused")
    void lengthLimit() {
        assertEquals(1000, Message.length(new Message(laura, mario, "a".repeat(1000), NOW).getText()));
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, mario, "a".repeat(1001), NOW));
    }

    @Test
    @DisplayName("an emoji counts as one character, as in MySQL")
    void emojiIsOneCharacter() {
        String text = "😀".repeat(1000);

        assertEquals(2000, text.length());
        assertEquals(1000, Message.length(new Message(laura, mario, text, NOW).getText()));
    }

    @Test
    @DisplayName("an empty text, or one of only spaces, is refused")
    void blankRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, mario, "", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, mario, "   ", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, mario, null, NOW));
    }

    @Test
    @DisplayName("a message to oneself is refused")
    void toSelfRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Message(mario, mario, "Ciao", NOW));
    }

    @Test
    @DisplayName("sender, recipient and date are required")
    void nullsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Message(null, mario, "Ciao", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, null, "Ciao", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Message(laura, mario, "Ciao", null));
    }
}
