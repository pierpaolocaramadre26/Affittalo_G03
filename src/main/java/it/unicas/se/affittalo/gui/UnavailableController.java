package it.unicas.se.affittalo.gui;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import it.unicas.se.affittalo.config.PersistenceBootstrap;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;

/**
 * The screen «Servizio non disponibile, riprova più tardi», with a «Riprova»
 * button (task #79, user story #75 criterion 6).
 *
 * <h2>Why a screen and not an error dialog that closes the app</h2>
 * <p>Before this task the app showed an alert and then exited: to try again
 * the user had to reopen it. The criterion asks that the app stays usable, so
 * the window stays open and the user can retry once MySQL is back.
 *
 * <h2>Why the attempt runs on another thread</h2>
 * <p>Starting Spring takes a few seconds, and with MySQL off it waits for the
 * connection timeout. JavaFX draws the window on one single thread (the
 * "JavaFX Application Thread"): running the attempt there would freeze the
 * window, and the operating system could report "not responding". A
 * {@link Task} runs {@code call()} on a background thread and calls
 * {@code setOnSucceeded}/{@code setOnFailed} back on the JavaFX thread, the only
 * one allowed to touch the controls.
 *
 * <p>The controller does not know how to start the database: it receives the
 * attempt ({@code connect}) and what to do afterwards ({@code onConnected}) from
 * {@link AffittaloWindow}, so it only decides what the screen shows.
 */
public class UnavailableController {

    @FXML
    private Label messageLabel;

    @FXML
    private ProgressIndicator progress;

    @FXML
    private Button retryButton;

    /** Tries to start the persistence layer; throws if the database is still down. */
    private final Callable<PersistenceBootstrap> connect;

    /** Called on the JavaFX thread with the started bootstrap. */
    private final Consumer<PersistenceBootstrap> onConnected;

    public UnavailableController(Callable<PersistenceBootstrap> connect,
                                 Consumer<PersistenceBootstrap> onConnected) {
        this.connect = connect;
        this.onConnected = onConnected;
    }

    @FXML
    private void initialize() {
        messageLabel.setText(DatabaseUnavailableException.MESSAGE);
    }

    @FXML
    private void onRetry() {
        setConnecting(true);

        Task<PersistenceBootstrap> attempt = new Task<>() {
            @Override
            protected PersistenceBootstrap call() throws Exception {
                return connect.call();
            }
        };
        attempt.setOnSucceeded(done -> onConnected.accept(attempt.getValue()));
        attempt.setOnFailed(failed -> {
            // Still down: same message, button enabled again for another try.
            setConnecting(false);
            messageLabel.setText(DatabaseUnavailableException.MESSAGE);
        });

        Thread worker = new Thread(attempt, "affittalo-db-retry");
        // A daemon thread does not keep the JVM alive if the user closes the
        // window while the attempt is still running.
        worker.setDaemon(true);
        worker.start();
    }

    /** While connecting: spinner on, button off (no double clicks), message hidden. */
    private void setConnecting(boolean connecting) {
        retryButton.setDisable(connecting);
        if (connecting) {
            retryButton.setText("Connessione in corso…");
        } else {
            retryButton.setText("Riprova");
        }
        Forms.setShown(progress, connecting);
        Forms.setShown(messageLabel, !connecting);
    }
}
