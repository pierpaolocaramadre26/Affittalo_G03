package it.unicas.se.affittalo.error;

/**
 * Somebody tried to publish a listing while nobody is logged in (task #68:
 * «chiamabile solo con un utente collegato»).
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
}
