package it.unicas.se.affittalo.gui;

import java.util.List;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ReviewException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.service.ReviewService;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * The window opened by «Recensisci» (task #209, user story #160, criteria 2,
 * 3 and 10): five stars and an optional comment.
 *
 * <p>The same window serves both sides of the rental. The renter opens it
 * from «Richieste inviate» and reviews the owner, the owner opens it from
 * «Richieste ricevute» and reviews the renter: the title says whom. Who is
 * who is decided by {@link ReviewService} from the user logged in, so the
 * window passes only the booking, the rating and the comment.
 *
 * <p>The stars are five ToggleButtons in one ToggleGroup: at most one is
 * selected, its number is the rating, and it is drawn «★» together with the
 * ones before it, the others «☆». Clicking the selected star again leaves
 * no star: the rating is missing, and pressing «Pubblica» shows «Scegli un
 * voto da 1 a 5» (criterion 4).
 *
 * <p>Every message comes from the service, with the exact text of the
 * criteria. «Recensione pubblicata» appears only after
 * {@link ReviewService#review} has returned, i.e. after the database has
 * saved the review (criterion 10); then the stars, the comment and
 * «Pubblica» are disabled, so the same review cannot be sent twice.
 */
public class ReviewController {

    static final String FXML_FILE = "recensione.fxml";

    static final String WINDOW_TITLE = "Recensisci";

    static final String FULL_STAR = "★";
    static final String EMPTY_STAR = "☆";

    @FXML
    private Label titleLabel;

    @FXML
    private Label itemLabel;

    @FXML
    private ToggleGroup stars;

    @FXML
    private ToggleButton star1;

    @FXML
    private ToggleButton star2;

    @FXML
    private ToggleButton star3;

    @FXML
    private ToggleButton star4;

    @FXML
    private ToggleButton star5;

    @FXML
    private TextArea commentArea;

    @FXML
    private Label counterLabel;

    @FXML
    private Button publishButton;

    @FXML
    private Label formError;

    @FXML
    private Label doneLabel;

    private final ReviewService reviews;
    private final Booking booking;
    private final boolean authorIsRenter;

    private List<ToggleButton> starButtons;

    /**
     * @param authorIsRenter true from «Richieste inviate» (the renter reviews
     *                       the owner), false from «Richieste ricevute»; it
     *                       only changes the title of the window
     */
    public ReviewController(ReviewService reviews, Booking booking, boolean authorIsRenter) {
        this.reviews = reviews;
        this.booking = booking;
        this.authorIsRenter = authorIsRenter;
    }

    /**
     * Opens the window over {@code owner} and waits until it is closed.
     * Static so that both tabs open it in the same way, without a Navigator.
     */
    static void open(Window owner, ReviewService reviews, Booking booking, boolean authorIsRenter) {
        ReviewController controller = new ReviewController(reviews, booking, authorIsRenter);
        Stage window = new Stage();
        window.initOwner(owner);
        window.initModality(Modality.WINDOW_MODAL);
        window.setTitle(WINDOW_TITLE);
        window.setResizable(false);
        Scene scene = new Scene(Navigator.load(FXML_FILE, controller));
        scene.getStylesheets().add(Navigator.styleSheet());
        window.setScene(scene);
        window.showAndWait();
    }

    @FXML
    private void initialize() {
        titleLabel.setText(title(booking, authorIsRenter));
        itemLabel.setText("Noleggio di «" + booking.getItem().getTitle() + "»\n"
                + AvailabilityController.describePeriod(booking.getStartDate(), booking.getEndDate()));

        starButtons = List.of(star1, star2, star3, star4, star5);
        // Every time the selected star changes (or none is left) the stars are drawn again.
        stars.selectedToggleProperty().addListener((property, before, now) -> drawStars());
        drawStars();

        commentArea.textProperty().addListener((property, before, now) -> updateCounter());
        updateCounter();
    }

    @FXML
    private void onPublish() {
        publish();
        // A message appeared: the window adapts its height.
        Forms.fitWindow(publishButton);
    }

    @FXML
    private void onClose() {
        ((Stage) publishButton.getScene().getWindow()).close();
    }

    /**
     * Asks the service to publish the review. Kept apart from
     * {@link #onPublish} so that the tests can call it without a window.
     *
     * @return true if the review was saved; false if the service refused it,
     *         and the reason is in the red label
     */
    boolean publish() {
        Forms.hideError(formError);
        Forms.hideError(doneLabel);
        try {
            reviews.review(booking, rating(), commentArea.getText());
        } catch (ReviewException refused) {
            // «Scegli un voto da 1 a 5», «Il commento supera i 500 caratteri»,
            // «Hai già recensito questo noleggio», «Puoi recensire solo un
            // noleggio concluso» (criteria 4 to 7). The window stays open.
            Forms.showError(formError, refused.getMessage());
            return false;
        } catch (DatabaseUnavailableException unreachable) {
            // Criterion 10: the save failed, nothing has been saved.
            Forms.showError(formError, unreachable.getMessage());
            return false;
        }
        // Criterion 10: only now, after the save.
        Forms.showError(doneLabel, ReviewService.PUBLISHED);
        for (ToggleButton star : starButtons) {
            star.setDisable(true);
        }
        commentArea.setDisable(true);
        publishButton.setDisable(true);
        return true;
    }

    /** The rating chosen: the number of the selected star, null if none is selected. */
    Integer rating() {
        Toggle selected = stars.getSelectedToggle();
        if (selected == null) {
            return null;
        }
        return starButtons.indexOf((ToggleButton) selected) + 1;
    }

    /** The selected star and the ones before it full, the others empty. */
    private void drawStars() {
        Integer rating = rating();
        int full;
        if (rating == null) {
            full = 0;
        } else {
            full = rating;
        }
        for (int i = 0; i < starButtons.size(); i++) {
            ToggleButton star = starButtons.get(i);
            if (i < full) {
                star.setText(FULL_STAR);
                if (!star.getStyleClass().contains("stella-piena")) {
                    star.getStyleClass().add("stella-piena");
                }
            } else {
                star.setText(EMPTY_STAR);
                star.getStyleClass().removeAll("stella-piena");
            }
        }
    }

    /** «12/500» under the comment, red past the limit of criterion 3. */
    private void updateCounter() {
        int length = commentArea.getText() == null ? 0 : commentArea.getText().length();
        counterLabel.setText(length + "/" + Review.MAX_COMMENT_LENGTH);
        if (length > Review.MAX_COMMENT_LENGTH) {
            if (!counterLabel.getStyleClass().contains("testo-errore")) {
                counterLabel.getStyleClass().add("testo-errore");
            }
        } else {
            counterLabel.getStyleClass().removeAll("testo-errore");
        }
    }

    /**
     * The title of the window: whom the review is for, the other side of the
     * booking. «Recensisci il proprietario Mario Rossi» for the renter,
     * «Recensisci il noleggiatore Laura Bianchi» for the owner.
     */
    static String title(Booking booking, boolean authorIsRenter) {
        if (authorIsRenter) {
            return "Recensisci il proprietario " + PublicProfileController.fullName(booking.getItem().getOwner());
        }
        return "Recensisci il noleggiatore " + PublicProfileController.fullName(booking.getRenter());
    }
}
