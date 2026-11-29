package it.unicas.se.affittalo.error;

/**
 * The database cannot be reached, or it stopped answering.
 *
 * <p>Unchecked (extends {@link RuntimeException}), like
 * {@code CatalogueUnavailableException} in Lab 04. The checked exceptions of
 * this package are refusals the user can fix (an email already taken, a field
 * left empty), so the compiler makes the GUI handle them. A database that is
 * down is a failure of the infrastructure: it can happen in any call, nobody
 * can fix it by typing something else, and forcing a {@code throws} on every
 * method would only add noise. The GUI catches it where it can tell the user.
 *
 * <p>The services translate Spring's {@code DataAccessException} into this one,
 * so the GUI never has to import anything from Spring.
 */
public class DatabaseUnavailableException extends RuntimeException {

    /** The text the user sees (user story #75, criterion 6). */
    public static final String MESSAGE = "Servizio non disponibile, riprova più tardi";

    /**
     * @param cause the original failure; never dropped, so that the stack trace
     *              still tells the developer what really happened
     */
    public DatabaseUnavailableException(Throwable cause) {
        super(MESSAGE, cause);
    }
}
