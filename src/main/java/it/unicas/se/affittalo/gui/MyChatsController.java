package it.unicas.se.affittalo.gui;

import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.ChatSummary;
import it.unicas.se.affittalo.service.MessageService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;

/**
 * The tab «Messaggi» of «Il mio profilo» (task #192, user story #153).
 *
 * <p>The rows come from {@link MessageService#myChats()}: one for each user,
 * the most recent chat first, with the last message already cut (criteria 1
 * and 2). A double click opens the chat window (criterion 4), which marks the
 * messages received as read (criterion 5); when that window is closed
 * Navigator calls {@link #reload()}, so the row is no longer bold.
 */
public class MyChatsController {

    static final String FXML_FILE = "messaggi.fxml";

    static final String NO_MESSAGES = "Non hai ancora messaggi";

    /** The CSS class that writes the row in bold (see stile.css). */
    static final String UNREAD_STYLE = "chat-non-letta";

    @FXML
    private TableView<ChatSummary> chatTable;

    @FXML
    private TableColumn<ChatSummary, String> userColumn;

    @FXML
    private TableColumn<ChatSummary, String> lastMessageColumn;

    @FXML
    private TableColumn<ChatSummary, String> dateColumn;

    @FXML
    private Label formError;

    private final MessageService messages;

    private Consumer<User> openChat = other -> { };

    public MyChatsController(MessageService messages) {
        this.messages = messages;
    }

    /** What a double click does with the other user of the chat (Navigator opens the window). */
    public void setOnOpenChat(Consumer<User> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            openChat = other -> { };
        } else {
            openChat = handler;
        }
    }

    @FXML
    private void initialize() {
        userColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(describeUser(row.getValue())));
        lastMessageColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                onOneLine(row.getValue().lastMessage())));
        dateColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                ChatController.DATE_TIME.format(row.getValue().lastSentAt())));
        chatTable.setPlaceholder(new Label(NO_MESSAGES));
        // Measured in bold, the widest case: the chats with unread messages are in bold.
        Forms.fitColumnsToContent(chatTable, Forms.HEADER_FONT);
        chatTable.setRowFactory(table -> new ChatRow());

        reload();
    }

    /** Reads the chats again: when the profile is opened and every time a chat window is closed. */
    public void reload() {
        Forms.hideError(formError);
        try {
            chatTable.getItems().setAll(messages.myChats());
        } catch (NotLoggedInException nobody) {
            chatTable.getItems().clear();
        } catch (DatabaseUnavailableException unreachable) {
            chatTable.getItems().clear();
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /** «Laura Bianchi», or «Laura Bianchi (2)» with two unread messages (criterion 3). */
    static String describeUser(ChatSummary chat) {
        String name = PublicProfileController.fullName(chat.other());
        if (chat.unread() == 0) {
            return name;
        }
        return name + " (" + chat.unread() + ")";
    }

    /** A message can have more than one line; in the table it must not make the row taller. */
    static String onOneLine(String text) {
        return text.replaceAll("\\R", " ");
    }

    /** A row in bold if the chat has unread messages (criterion 3); a double click opens it (criterion 4). */
    private final class ChatRow extends TableRow<ChatSummary> {

        ChatRow() {
            setOnMouseClicked(click -> {
                if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2 && !isEmpty()) {
                    openChat.accept(getItem().other());
                }
            });
        }

        @Override
        protected void updateItem(ChatSummary chat, boolean empty) {
            super.updateItem(chat, empty);
            // JavaFX reuses the rows: the class is always removed first.
            getStyleClass().remove(UNREAD_STYLE);
            if (!empty && chat != null && chat.unread() > 0) {
                getStyleClass().add(UNREAD_STYLE);
            }
        }
    }
}
