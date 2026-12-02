package it.unicas.se.affittalo.error;

/**
 * Base class of the errors that publishing a listing can report to the user
 * (user story #3).
 *
 * <p>Checked (extends {@link Exception}), like {@link RegistrationException}:
 * the compiler forces the GUI to handle the refusal and show its message,
 * instead of letting the application crash.
 */
public class ListingException extends Exception {

    public ListingException(String message) {
        super(message);
    }
}
