package it.unicas.se.affittalo.error;

/**
 * Somebody tried to publish a listing while nobody is logged in (task #68:
 * «chiamabile solo con un utente collegato»).
 *
 * <p>The GUI already disables «Pubblica annuncio» in that case (user story #75,
 * criterion 5), so normally this never happens: the service checks anyway,
 * because the rule must hold whoever calls it, not only the main window.
 */
public class NotLoggedInException extends ListingException {

    /** The text the user sees; the same as the tooltip of the disabled button. */
    public static final String MESSAGE = "Accedi per pubblicare un annuncio";

    public NotLoggedInException() {
        super(MESSAGE);
    }
}
