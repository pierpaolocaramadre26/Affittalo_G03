package it.unicas.se.affittalo.error;

/**
 * A review that cannot be published (user story #160, task #207). The text
 * is the one the user reads, taken word by word from the criteria
 * («Scegli un voto da 1 a 5», «Il commento supera i 500 caratteri»,
 * «Hai già recensito questo noleggio», «Puoi recensire solo un noleggio
 * concluso»).
 *
 * <p>Checked, like {@link BookingException} and {@link MessageException}:
 * the review window has to show it and stay open, so that the user can
 * correct the rating or the comment. A database that cannot be reached is
 * not a refusal the user can fix: it is {@link DatabaseUnavailableException}.
 */
public class ReviewException extends Exception {

    public ReviewException(String message) {
        super(message);
    }
}
