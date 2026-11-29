package it.unicas.se.affittalo.error;

/**
 * The email and the password do not match any account (user story #75).
 *
 * <p>Checked, like the registration errors: the user can fix it by typing
 * again, and the compiler makes the GUI show the message.
 *
 * <p>One single message, whatever went wrong: unknown email, wrong password or
 * an empty field (criterion 2). Saying "this email does not exist" would let
 * anyone find out who is registered.
 */
public class InvalidCredentialsException extends Exception {

    /** The text the user sees. */
    public static final String MESSAGE = "Email o password errate";

    public InvalidCredentialsException() {
        super(MESSAGE);
    }
}
