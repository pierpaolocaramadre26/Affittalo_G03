package it.unicas.se.affittalo.gui;

import java.util.Collection;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.stage.Window;

/**
 * Small presentation helpers shared by the controllers: the red error label,
 * the red border on a wrong field, an information dialog.
 *
 * <p>No business rule here: the rules live in the services, which say what is
 * wrong; these methods only decide how it looks.
 */
final class Forms {

    /** The CSS class that draws the red border (see stile.css). */
    static final String ERROR_STYLE = "campo-errore";

    private Forms() {
    }

    static void showError(Label label, String text) {
        label.setText(text);
        setShown(label, true);
    }

    static void hideError(Label label) {
        label.setText("");
        setShown(label, false);
    }

    /** Red border on the field, and the cursor in it. */
    static void markInvalid(Control field) {
        if (!field.getStyleClass().contains(ERROR_STYLE)) {
            field.getStyleClass().add(ERROR_STYLE);
        }
        field.requestFocus();
    }

    /** Removes the red border from all the fields. */
    static void clearInvalid(Collection<? extends Control> fields) {
        for (Control field : fields) {
            field.getStyleClass().remove(ERROR_STYLE);
        }
    }

    /**
     * Shows or hides a node. "Managed" too: a hidden node that is still managed
     * keeps its space in the layout and leaves a hole.
     */
    static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    static void inform(Window owner, String header, String text) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setTitle("Affittalo");
        alert.setHeaderText(header);
        alert.setContentText(text);
        alert.showAndWait();
    }

    static boolean confirm(Window owner, String header, String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(owner);
        alert.setTitle("Affittalo");
        alert.setHeaderText(header);
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }
}
