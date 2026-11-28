package it.unicas.se.affittalo.error;

/** A field of the registration form is missing or not valid. */
public class InvalidRegistrationDataException extends RegistrationException {

    public InvalidRegistrationDataException(String message) {
        super(message);
    }
}
