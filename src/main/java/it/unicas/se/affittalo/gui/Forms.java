package it.unicas.se.affittalo.gui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collection;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.stage.Window;
import javafx.util.StringConverter;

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

    /** How a date is shown in a date picker: always «gg/mm/aaaa», e.g. 05/12/2026. */
    static final DateTimeFormatter DATE_SHOWN = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    /**
     * How a typed date is read: day and month with one or two digits
     * («5/12/2026» and «05/12/2026» are the same day), year with four digits.
     * STRICT refuses impossible dates such as 31/02/2027 instead of moving
     * them to the next valid day.
     */
    static final DateTimeFormatter DATE_TYPED = DateTimeFormatter.ofPattern("d/M/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private Forms() {
    }

    /**
     * Lets the user type the dates «gg/mm/aaaa» in the text field of the date
     * pickers, besides choosing them from the calendar.
     *
     * <h2>Why it is needed</h2>
     * <p>Before this fix the pickers were declared {@code editable="false"} in
     * the FXML: the text field took the focus (blue border) but ignored the
     * keys, so a typed date never appeared. Making them editable is not enough:
     * the default converter of JavaFX follows the language of the computer
     * (on an Italian Mac «gg/mm/aa», two-digit year) and the value is updated
     * only on Enter or when the field loses the focus, so «Invia richiesta»
     * would stay disabled while the user is still in the field.
     *
     * <h2>What it does</h2>
     * <ul>
     *   <li>a converter fixed to «gg/mm/aaaa», whatever the language of the
     *       computer; a date chosen from the calendar is written the same way;</li>
     *   <li>as soon as the typed text is a complete, valid date (10 characters,
     *       e.g. 15/12/2026) it becomes the value of the picker, so the summary
     *       and the checks of the service run at once, as with the calendar;</li>
     *   <li>an emptied field means "no date";</li>
     *   <li>on Enter or when the field loses the focus JavaFX converts the text
     *       too (then «5/12/2026» is also accepted); an impossible text such as
     *       «31/02/2027» is refused and the field goes back to the last valid date.</li>
     * </ul>
     *
     * <p>The FXML must declare the pickers {@code editable="true"}; this method
     * sets it again anyway, so a picker is never left read-only by mistake.
     */
    static void allowTypedDates(DatePicker... pickers) {
        for (DatePicker picker : pickers) {
            picker.setEditable(true);
            picker.setConverter(new StringConverter<>() {
                @Override
                public String toString(LocalDate date) {
                    return date == null ? "" : DATE_SHOWN.format(date);
                }

                @Override
                public LocalDate fromString(String text) {
                    // Blank text = no date. A wrong text throws DateTimeParseException:
                    // JavaFX catches it and puts back the previous value.
                    return text == null || text.isBlank() ? null : LocalDate.parse(text.trim(), DATE_TYPED);
                }
            });
            picker.getEditor().textProperty().addListener((property, before, now) -> {
                if (now == null || now.isBlank()) {
                    picker.setValue(null);
                    return;
                }
                LocalDate typed = parseTypedDate(now);
                // Only a complete date written as JavaFX would write it: otherwise the
                // field would be rewritten (e.g. 5/1/2026 -> 05/01/2026) while typing.
                if (typed != null && DATE_SHOWN.format(typed).equals(now.trim())) {
                    picker.setValue(typed);
                }
            });
        }
    }

    /**
     * The date written in «gg/mm/aaaa», or {@code null} if the text is not a
     * valid date (incomplete, letters, 31/02, ...).
     */
    static LocalDate parseTypedDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim(), DATE_TYPED);
        } catch (DateTimeParseException notADate) {
            return null;
        }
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

    /**
     * Resizes the window to the size its content asks for, after a part of a
     * dialog has been shown or hidden (summary, error messages).
     *
     * <p>A {@link javafx.stage.Stage} takes the size of its scene only when it
     * opens. If something appears later, the window keeps its old size and the
     * layout squeezes the nodes on top of each other (a table can be shrunk
     * until the fields below overlap its rows); the user would have to drag
     * the border of the window. {@link Window#sizeToScene()} recomputes the
     * size, so the window grows when the summary appears and shrinks back
     * when it disappears.
     *
     * @param anyNode any node of the dialog; nothing happens if it is not in a
     *                window yet (e.g. while the FXML is still loading)
     */
    static void fitWindow(Node anyNode) {
        Scene scene = anyNode.getScene();
        if (scene != null && scene.getWindow() != null) {
            scene.getWindow().sizeToScene();
        }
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
