package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;

/**
 * Task #216: the style classes chosen by the code exist in stile.css, so a
 * renamed class cannot leave a pill or a bubble without colours.
 */
@DisplayName("#216 Stili delle pastiglie e delle bolle")
class RestyleStylesTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    @ParameterizedTest(name = "{0}")
    @EnumSource(BookingStatus.class)
    @DisplayName("ogni stato ha la sua classe, definita in stile.css")
    void everyStatusHasAPill(BookingStatus status) throws IOException {
        String style = MyRequestsController.statusStyle(status);

        assertEquals("stato-" + status.name().toLowerCase().replace('_', '-'), style);
        assertTrue(styleSheet().contains("." + style), style);
    }

    @Test
    @DisplayName("i miei messaggi a destra in blu notte, quelli dell'altro a sinistra")
    void bubbles() throws IOException {
        User mario = user(1L, "Mario", "mario@example.com");
        User laura = user(2L, "Laura", "laura@example.com");
        Message fromLaura = new Message(laura, mario, "Ciao", LocalDateTime.of(2026, 12, 14, 9, 5));
        Message fromMario = new Message(mario, laura, "Ciao Laura", LocalDateTime.of(2026, 12, 14, 9, 12));

        // Mario is logged in, Laura is the other user of the chat.
        assertEquals(ChatController.OTHER_BUBBLE, ChatController.bubbleStyle(fromLaura, laura));
        assertEquals(ChatController.MY_BUBBLE, ChatController.bubbleStyle(fromMario, laura));
        assertTrue(styleSheet().contains("." + ChatController.MY_BUBBLE));
        assertTrue(styleSheet().contains("." + ChatController.OTHER_BUBBLE));
    }

    private static User user(long id, String firstName, String email) {
        User user = new User(firstName, "Rossi", email, "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static String styleSheet() throws IOException {
        try (InputStream css = RestyleStylesTest.class.getResourceAsStream("stile.css")) {
            return new String(css.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
