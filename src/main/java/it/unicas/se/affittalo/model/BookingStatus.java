package it.unicas.se.affittalo.model;

/**
 * Where a booking is in its life (user story #96).
 *
 * <pre>
 * PENDING ──► CONFIRMED ──► IN_PROGRESS ──► COMPLETED
 *    │            │
 *    ▼            ▼
 * REJECTED    CANCELLED
 * </pre>
 *
 * <p>The constant names go into the database ("PENDING"); the Italian label
 * is what the user sees on screen («In attesa»). Keeping the two apart means
 * the label can be reworded without touching a single row.
 */
public enum BookingStatus {
    PENDING("In attesa"),
    CONFIRMED("Confermata"),
    REJECTED("Rifiutata"),
    IN_PROGRESS("In corso"),
    COMPLETED("Conclusa"),
    CANCELLED("Annullata");

    private final String label;

    BookingStatus(String label) {
        this.label = label;
    }

    /** The Italian text to show in the GUI, e.g. «In attesa». */
    public String getLabel() {
        return label;
    }
}
