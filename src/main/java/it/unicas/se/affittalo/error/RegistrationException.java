package it.unicas.se.affittalo.error;

/**
 * Base class of the errors that registration can report to the user.
 *
 * <p>Checked (extends {@link Exception}), as in Lab 04: the compiler forces
 * whoever calls the service (the GUI) to handle the failure and show a
 * message, instead of letting the application crash.
 */
public class RegistrationException extends Exception {

    public RegistrationException(String message) {
        super(message);
    }

    public RegistrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
