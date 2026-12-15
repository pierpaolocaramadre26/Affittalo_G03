package it.unicas.se.affittalo.gui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/**
 * The window that invites a visitor to log in or to register (task #146, user
 * story #145).
 *
 * <p>One window for every action that needs an account: it receives the
 * message to show, so «Pubblica annuncio» and «Richiedi» use the same FXML
 * with a different text. The controller only remembers what the visitor
 * picked and closes the window; {@link Navigator#openLoginInvite(String)}
 * then shows the login or the registration screen. Closing the window with
 * the X leaves the choice at {@link Choice#NONE}, so nothing changes
 * (criterion 7).
 */
public class LoginInviteController {

    static final String FXML_FILE = "invito-accesso.fxml";

    static final String WINDOW_TITLE = "Accesso richiesto";

    /** Criterion 2: shown when a visitor clicks «Pubblica annuncio». */
    public static final String PUBLISH_MESSAGE = "Solo gli utenti registrati possono pubblicare un annuncio";

    /** Criterion 3: shown when a visitor clicks «Richiedi» on the details of a listing. */
    public static final String REQUEST_MESSAGE = "Solo gli utenti registrati possono richiedere un noleggio";

    /** Task #189, user story #152 criterion 3: shown when a visitor clicks «Contatta». */
    public static final String CONTACT_MESSAGE = "Solo gli utenti registrati possono contattare un proprietario";

    /** What the visitor picked before the window was closed. */
    enum Choice {
        LOGIN,
        REGISTER,
        /** Closed with the X: back to the previous screen, nothing changes. */
        NONE
    }

    @FXML
    private Label messageLabel;

    private final String message;

    private Choice choice = Choice.NONE;

    public LoginInviteController(String message) {
        this.message = message;
    }

    @FXML
    private void initialize() {
        messageLabel.setText(message);
    }

    /** Criterion 5: «Accedi» closes the window, then the login screen opens. */
    @FXML
    private void onLogin() {
        close(Choice.LOGIN);
    }

    /** Criterion 6: «Registrati» closes the window, then the registration screen opens. */
    @FXML
    private void onRegister() {
        close(Choice.REGISTER);
    }

    Choice choice() {
        return choice;
    }

    String message() {
        return message;
    }

    private void close(Choice picked) {
        choice = picked;
        ((Stage) messageLabel.getScene().getWindow()).close();
    }
}
