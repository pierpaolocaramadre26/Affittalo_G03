package it.unicas.se.affittalo.error;

/** Another account already uses this email. */
public class EmailAlreadyRegisteredException extends RegistrationException {

    public EmailAlreadyRegisteredException(String email) {
        super("an account with email " + email + " already exists");
    }

    public EmailAlreadyRegisteredException(String email, Throwable cause) {
        super("an account with email " + email + " already exists", cause);
    }
}
