package it.unicas.se.affittalo.error;

/**
 * A field of the publish form is missing or not valid (user story #3,
 * criteria 3, 4 and 5; user story #128, criteria 2, 3, 4, 7 and 8 for the
 * photos).
 *
 * <p>It says <em>which</em> field, so that the GUI can highlight it, and its
 * message is the exact text the user reads, e.g. «Il prezzo deve essere
 * maggiore di 0».
 */
public class InvalidListingDataException extends ListingException {

    /** The fields of the publish form that a rule can refuse. */
    public enum Field {
        TITLE,
        DESCRIPTION,
        CATEGORY,
        CITY,
        PRICE_PER_DAY,
        DEPOSIT,
        /** The photos as a whole: too few, too many, or one file that is not a valid JPG or PNG. */
        PHOTOS
    }

    private final Field field;

    /**
     * @param field   the wrong field, or {@code null} when the whole form is missing
     * @param message the text for the user
     */
    public InvalidListingDataException(Field field, String message) {
        super(message);
        this.field = field;
    }

    /** The wrong field, or {@code null} when the whole form is missing. */
    public Field getField() {
        return field;
    }
}
