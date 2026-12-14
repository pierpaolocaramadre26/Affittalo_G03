package it.unicas.se.affittalo.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.MessageException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.UnreadCount;

/**
 * Sends messages and reads the chat between the logged-in user and another
 * user (task #186, user story #152).
 *
 * <p>The chat window (task #188) calls {@link #conversationWith} when it opens and
 * again every 5 seconds (criterion 10), and {@link #send} when the user
 * presses «Invia».
 *
 * <p>The list of chats (task #190, user story #153) comes from {@link #myChats};
 * {@link #markAsRead} is for when one of them is opened.
 *
 * <h2>Why there is no {@code @Transactional}</h2>
 * <p>Each method does one write or only reads, and the repository opens its own
 * transaction. As in {@link AuthService}: with {@code @Transactional} here, a
 * database that is down would fail inside Spring's proxy, before the
 * {@code catch} that turns it into the text of the criteria.
 */
@Service
public class MessageService {

    /** Criterion 3: the text of the invitation window, also the text of {@link NotLoggedInException}. */
    public static final String NOT_LOGGED_IN = "Solo gli utenti registrati possono contattare un proprietario";
    /** Criterion 7. */
    public static final String EMPTY = "Scrivi un messaggio";
    /** Criterion 8. */
    public static final String TOO_LONG = "Il messaggio supera i " + Message.MAX_LENGTH + " caratteri";
    /** Criterion 9. */
    public static final String NOT_SENT = "Messaggio non inviato, riprova";
    /**
     * Not written in the criteria: criterion 2 hides «Contatta» on one's own
     * listings, this is the same rule checked again in the service.
     */
    public static final String TO_YOURSELF = "Non puoi scrivere a te stesso";

    /**
     * The list of chats shows only the first 50 characters of the last message
     * (user story #153), followed by «…» if the message is longer.
     */
    public static final int PREVIEW_LENGTH = 50;

    private final MessageRepository messages;
    private final AuthService auth;
    private final Clock clock;

    @Autowired
    public MessageService(MessageRepository messages, AuthService auth) {
        this(messages, auth, Clock.systemDefaultZone());
    }

    MessageService(MessageRepository messages, AuthService auth, Clock clock) {
        this.messages = messages;
        this.auth = auth;
        this.clock = clock;
    }

    /**
     * Criterion 5: the text already in the field when the chat is opened from a listing.
     */
    public static String firstTextFor(Item item) {
        return "Ciao, ti scrivo per il tuo annuncio «" + item.getTitle() + "».";
    }

    /**
     * Sends a message from the logged-in user to {@code to}.
     *
     * <p>Spaces at the start and at the end are removed before saving; the
     * 1000 characters are counted on what is saved. The message is returned
     * only after it is in the database (criterion 9): the window adds it to the
     * chat only then.
     *
     * @return the saved message, with its id and date
     * @throws NotLoggedInException if nobody is logged in
     * @throws MessageException with the text of the criteria: empty text, more
     *         than 1000 characters, message to oneself, or the database that
     *         did not save it («Messaggio non inviato, riprova»)
     */
    public Message send(User to, String text) throws NotLoggedInException, MessageException {
        User sender = currentUser();
        if (to == null || to.getId() == null) {
            throw new IllegalArgumentException("the recipient must be a saved user");
        }
        if (Message.isSameUser(sender, to)) {
            throw new MessageException(TO_YOURSELF);
        }
        if (text == null || text.isBlank()) {
            throw new MessageException(EMPTY);
        }
        String body = text.strip();
        if (Message.length(body) > Message.MAX_LENGTH) {
            throw new MessageException(TOO_LONG);
        }
        try {
            return messages.saveAndFlush(new Message(sender, to, body, LocalDateTime.now(clock)));
        } catch (DataAccessException | TransactionException notSaved) {
            throw new MessageException(NOT_SENT, notSaved);
        }
    }

    /**
     * The conversation between the logged-in user and {@code other}, from the
     * oldest message to the most recent (criterion 6). The same list whoever
     * of the two asks for it (criterion 4).
     *
     * @throws NotLoggedInException if nobody is logged in
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public List<Message> conversationWith(User other) throws NotLoggedInException {
        User user = currentUser();
        checkOther(other);
        try {
            return messages.findChat(user.getId(), other.getId());
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Only the messages of the conversation sent after {@code after}, from the
     * oldest: for the update every 5 seconds (criterion 10), the window passes
     * the date of the last message it shows.
     *
     * @throws NotLoggedInException if nobody is logged in
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public List<Message> conversationWith(User other, LocalDateTime after) throws NotLoggedInException {
        User user = currentUser();
        checkOther(other);
        if (after == null) {
            return conversationWith(other);
        }
        try {
            return messages.findChatAfter(user.getId(), other.getId(), after);
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The chats of the logged-in user, one row for every other user they have
     * messages with, from the one with the most recent message (task #190,
     * user story #153). Empty if they have no messages.
     *
     * @throws NotLoggedInException if nobody is logged in
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public List<ChatSummary> myChats() throws NotLoggedInException {
        User user = currentUser();
        try {
            // How many unread messages each user has sent: sender id -> count.
            Map<Long, Long> unreadBySender = new HashMap<>();
            for (UnreadCount count : messages.countUnreadBySender(user.getId())) {
                unreadBySender.put(count.senderId(), count.unread());
            }

            // One row per chat, built from the last message of that chat.
            List<ChatSummary> chats = new ArrayList<>();
            for (Message last : messages.findLastOfEachChat(user.getId())) {
                chats.add(chatSummaryOf(user, last, unreadBySender));
            }
            return chats;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Marks as read all the messages the logged-in user has received from
     * {@code other} (task #190, user story #153). The messages sent to
     * {@code other} do not change. Doing it twice changes nothing.
     *
     * @throws NotLoggedInException if nobody is logged in
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public void markAsRead(User other) throws NotLoggedInException {
        User user = currentUser();
        checkOther(other);
        try {
            messages.markAsRead(other.getId(), user.getId());
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    private static ChatSummary chatSummaryOf(User user, Message last, Map<Long, Long> unreadBySender) {
        // The other user of the chat: if I sent the last message it is the
        // recipient, otherwise it is the sender.
        User other;
        if (Message.isSameUser(user, last.getSender())) {
            other = last.getRecipient();
        } else {
            other = last.getSender();
        }
        return new ChatSummary(other, preview(last.getText()), last.getSentAt(),
                unreadBySender.getOrDefault(other.getId(), 0L));
    }

    /** Counts the characters as {@link Message#length}, so an emoji is never cut in half. */
    private static String preview(String text) {
        if (Message.length(text) <= PREVIEW_LENGTH) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, PREVIEW_LENGTH)) + "…";
    }

    private static void checkOther(User other) {
        if (other == null || other.getId() == null) {
            throw new IllegalArgumentException("the other user must be a saved user");
        }
    }

    private User currentUser() throws NotLoggedInException {
        User user = auth.currentUser().orElse(null);
        if (user == null || user.getId() == null) {
            throw new NotLoggedInException(NOT_LOGGED_IN);
        }
        return user;
    }
}
