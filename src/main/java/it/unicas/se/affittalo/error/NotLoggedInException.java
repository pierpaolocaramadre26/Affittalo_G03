package it.unicas.se.affittalo.error;

/**
 * Somebody tried to publish a listing (task #68: «chiamabile solo con un
 * utente collegato») or to send or read a message (task #186) while nobody
 * is logged in.
 *
 * <p>In that case the GUI opens the invitation to log in or to register
 * instead of the form (user story #145, task #146), so normally this never
 * happens: the service checks anyway,
 * because the rule must hold whoever calls it, not only the main window.
 */
public class NotLoggedInException extends ListingException {

    /** The text the user sees if the service refuses the listing. */
    public static final String MESSAGE = "Accedi per pubblicare un annuncio";

    public NotLoggedInException() {
        super(MESSAGE);
    }

    /**
     * For the other services that need a logged-in user, each with the text
     * of its own criteria (e.g. the messages of user story #152).
     */
    public NotLoggedInException(String message) {
        super(message);
    }
}
