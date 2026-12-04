package it.unicas.se.affittalo.error;

public class AvailabilityException extends Exception {

    public enum Field {
        START_DATE,
        END_DATE
    }

    private final Field field;

    public AvailabilityException(Field field, String message) {
        super(message);
        this.field = field;
    }

    public Field getField() {
        return field;
    }
}
