package it.unicas.se.affittalo.error;

/**
 * Another account already uses this email (user story #19, criterion 5).
 *
 * <p>The message is the text the user reads; the email itself stays available
 * through {@link #getEmail()} for logs and tests.
 */
public class EmailAlreadyRegisteredException extends RegistrationException {

    /** The text the user sees. */
    public static final String MESSAGE = "Email già in uso";

    private final String email;

    public EmailAlreadyRegisteredException(String email) {
        super(MESSAGE);
        this.email = email;
    }

    public EmailAlreadyRegisteredException(String email, Throwable cause) {
        super(MESSAGE, cause);
        this.email = email;
    }

    /** The email that was already taken. */
    public String getEmail() {
        return email;
    }
}
