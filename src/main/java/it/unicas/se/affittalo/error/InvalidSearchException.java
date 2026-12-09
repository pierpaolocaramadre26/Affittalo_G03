package it.unicas.se.affittalo.error;

public class InvalidSearchException extends Exception {

    public enum Field {
        FROM,
        TO,
        /** «Prezzo minimo» of the list screen. */
        MIN_PRICE,
        MAX_PRICE
    }

    private final Field field;

    public InvalidSearchException(Field field, String message) {
        super(message);
        this.field = field;
    }

    public Field getField() {
        return field;
    }
}
