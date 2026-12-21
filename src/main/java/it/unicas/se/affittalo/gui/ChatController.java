package it.unicas.se.affittalo.gui;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.MessageException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.MessageService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * The chat window with one other user (task #188, user story #152).
 *
 * <p>Only the service decides what can be sent and what is saved: this class
 * shows the conversation, passes the text to {@link MessageService#send} and
 * shows what it answers. A message is added to the list only when the service
 * returns it, i.e. after it is in the database (criterion 9).
 *
 * <p>The update every 5 seconds (criterion 10) is a JavaFX {@link Timeline}:
 * it runs on the JavaFX thread, so it can change the list directly, and it is
 * started by Navigator when the window is shown and stopped when it is closed,
 * so a closed chat does not keep querying the database.
 */
public class ChatController {

    static final String FXML_FILE = "chat.fxml";

    static final Duration REFRESH_EVERY = Duration.seconds(5);

    static final String YOU = "Tu";

    /** Task #189: the button that opens the chat, in the details and in the public profile. */
    static final String CONTACT_BUTTON = "Contatta";

    static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private Label titleLabel;

    @FXML
    private ListView<Message> messageList;

    @FXML
    private TextArea messageField;

    @FXML
    private Button sendButton;

    @FXML
    private Label formError;

    private final MessageService messages;
    private final User other;
    private final Item fromItem;

    // The ids already in the list: a message can come back both from «Invia»
    // and from the next update, and must be shown once.
    private final Set<Long> shown = new HashSet<>();

    private Timeline refresh;

    /**
     * @param fromItem the listing the chat was opened from, or null when it is
     *                 opened from elsewhere (for example the list of chats of
     *                 task #192): only with a listing is the field pre-filled
     */
    public ChatController(MessageService messages, User other, Item fromItem) {
        this.messages = messages;
        this.other = other;
        this.fromItem = fromItem;
    }

    @FXML
    private void initialize() {
        titleLabel.setText(windowTitle(other));
        messageList.setCellFactory(list -> new MessageCell(other));
        if (fromItem != null) {
            // Criterion 5.
            messageField.setText(MessageService.firstTextFor(fromItem));
        }
        refresh = new Timeline(new KeyFrame(REFRESH_EVERY, event -> refresh()));
        refresh.setCycleCount(Animation.INDEFINITE);
        loadConversation();
    }

    public void startRefreshing() {
        refresh.play();
    }

    public void stopRefreshing() {
        refresh.stop();
    }

    @FXML
    private void onSend() {
        send();
    }

    /**
     * Sends the text of the field. On success the message is added at the
     * bottom and the field is emptied; on any refusal the reason is shown in
     * red and the text stays in the field, so nothing typed is lost
     * (criteria 7, 8 and 9). Kept apart from {@link #onSend} for the tests.
     *
     * @return true if the message was saved
     */
    boolean send() {
        Forms.hideError(formError);
        try {
            Message saved = messages.send(other, messageField.getText());
            add(List.of(saved));
            messageField.clear();
            return true;
        } catch (MessageException | NotLoggedInException refused) {
            Forms.showError(formError, refused.getMessage());
            return false;
        } catch (DatabaseUnavailableException unreachable) {
            Forms.showError(formError, MessageService.NOT_SENT);
            return false;
        }
    }

    /**
     * Asks only for the messages after the last one shown (criterion 10). Run
     * by the Timeline every 5 seconds; package-private so the tests can run
     * one update without waiting.
     */
    void refresh() {
        try {
            List<Message> newer = messages.conversationWith(other, lastSentAt());
            if (add(newer)) {
                messages.markAsRead(other);
            }
        } catch (NotLoggedInException loggedOut) {
            stopRefreshing();
        } catch (DatabaseUnavailableException unreachable) {
            // The next update will try again; the messages already shown stay.
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    private void loadConversation() {
        try {
            add(messages.conversationWith(other));
            // The user is reading the chat now: what the other user sent is read
            // (used by the unread count of task #190).
            messages.markAsRead(other);
        } catch (NotLoggedInException | DatabaseUnavailableException failure) {
            Forms.showError(formError, failure.getMessage());
        }
    }

    /** Adds the messages not shown yet, keeping the order, and scrolls to the last one. */
    private boolean add(List<Message> found) {
        boolean added = false;
        for (Message message : found) {
            if (message.getId() == null || shown.add(message.getId())) {
                messageList.getItems().add(message);
                added = true;
            }
        }
        if (added) {
            messageList.scrollTo(messageList.getItems().size() - 1);
        }
        return added;
    }

    private LocalDateTime lastSentAt() {
        List<Message> all = messageList.getItems();
        return all.isEmpty() ? null : all.get(all.size() - 1).getSentAt();
    }

    Timeline refreshTimeline() {
        return refresh;
    }

    static String windowTitle(User other) {
        return "Chat con " + PublicProfileController.fullName(other);
    }

    /** «Mario Rossi · 14/12/2026 23:45», or «Tu · …» for the messages of the user logged in. */
    static String heading(Message message, User other) {
        String sender = Message.isSameUser(message.getSender(), other)
                ? PublicProfileController.fullName(other) : YOU;
        return sender + " · " + DATE_TIME.format(message.getSentAt());
    }

    /** The style classes of the two kinds of bubble (task #216). */
    static final String MY_BUBBLE = "bolla-mia";
    static final String OTHER_BUBBLE = "bolla-altrui";

    /** Style of the bubble (task #216): the messages of the user logged in are «mine». */
    static String bubbleStyle(Message message, User other) {
        if (Message.isSameUser(message.getSender(), other)) {
            return OTHER_BUBBLE;
        }
        return MY_BUBBLE;
    }

    /**
     * One message of the list: sender, date and time in bold, the text under
     * them (criterion 6). Since task #216 the two labels sit in a bubble, on
     * the right for the user logged in and on the left for the other one.
     */
    static final class MessageCell extends ListCell<Message> {

        /**
         * Share of the width of the list a bubble may take: the bubbles of the
         * two users stay apart, and a long text wraps instead of filling the row.
         */
        private static final double BUBBLE_SHARE = 0.72;

        private final User other;

        MessageCell(User other) {
            this.other = other;
        }

        @Override
        protected void updateItem(Message message, boolean empty) {
            super.updateItem(message, empty);
            if (empty || message == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            Label heading = new Label(heading(message, other));
            heading.getStyleClass().add("intestazione-messaggio");
            Label text = new Label(message.getText());
            text.getStyleClass().add("testo-messaggio");
            text.setWrapText(true);
            // The width of the list, not of the cell: the list measures the cells
            // when they are still 0 wide, and the text would wrap at every letter.
            text.maxWidthProperty().bind(getListView().widthProperty().multiply(BUBBLE_SHARE));
            VBox bubble = new VBox(2, heading, text);
            String style = bubbleStyle(message, other);
            bubble.getStyleClass().addAll("bolla", style);
            bubble.setMaxWidth(Region.USE_PREF_SIZE);
            // The cell places its graphic: right for my messages, left for the others.
            if (MY_BUBBLE.equals(style)) {
                setAlignment(Pos.CENTER_RIGHT);
            } else {
                setAlignment(Pos.CENTER_LEFT);
            }
            setText(null);
            setGraphic(bubble);
        }
    }
}
