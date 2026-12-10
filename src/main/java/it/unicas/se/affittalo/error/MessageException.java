package it.unicas.se.affittalo.error;

/**
 * A message that cannot be sent (user story #152, task #186). The text is
 * the one the user reads, taken from the criteria. Nobody logged in is
 * {@link NotLoggedInException}, as asked by the task.
 *
 * <p>Checked, like the other refusals of this package: the chat window has to
 * show it, and must leave the text in the field (criterion 9).
 */
public class MessageException extends Exception {

    public MessageException(String message) {
        super(message);
    }

    public MessageException(String message, Throwable cause) {
        super(message, cause);
    }
}
