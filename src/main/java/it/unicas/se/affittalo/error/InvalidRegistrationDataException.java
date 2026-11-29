package it.unicas.se.affittalo.error;

/**
 * A field of the registration form is missing or not valid.
 *
 * <p>It says <em>which</em> field, so that the GUI can draw a red border around
 * it (user story #19, criterion 3), and its message is the text the user reads
 * (criteria 4 and 6): as in Lab 04, the GUI shows {@code getMessage()} as it is.
 */
public class InvalidRegistrationDataException extends RegistrationException {

    /** The fields of the registration form. */
    public enum Field {
        FIRST_NAME,
        LAST_NAME,
        EMAIL,
        PASSWORD,
        CITY
    }

    private final Field field;

    /**
     * @param field   the wrong field, or {@code null} when the whole form is missing
     * @param message the text for the user, e.g. "Email non valida"
     */
    public InvalidRegistrationDataException(Field field, String message) {
        super(message);
        this.field = field;
    }

    /** The wrong field, or {@code null} when the whole form is missing. */
    public Field getField() {
        return field;
    }
}
