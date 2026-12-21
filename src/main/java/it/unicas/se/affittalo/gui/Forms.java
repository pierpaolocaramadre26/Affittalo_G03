package it.unicas.se.affittalo.gui;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Consumer;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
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
                    if (date == null) {
                        return "";
                    }
                    return DATE_SHOWN.format(date);
                }

                @Override
                public LocalDate fromString(String text) {
                    // Blank text = no date. A wrong text throws DateTimeParseException:
                    // JavaFX catches it and puts back the previous value.
                    if (text == null || text.isBlank()) {
                        return null;
                    }
                    return LocalDate.parse(text.trim(), DATE_TYPED);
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
    // Fonts used to measure the text of a table, the same as stile.css:
    // 14 px, the first of its families installed on this computer; bold for
    // the column titles, as the default JavaFX theme draws them.
    private static final String CSS_FAMILY = firstInstalled("Segoe UI", "Helvetica Neue", "Arial");
    static final Font CELL_FONT = Font.font(CSS_FAMILY, 14);
    static final Font HEADER_FONT = Font.font(CSS_FAMILY, FontWeight.BOLD, 14);

    /** Room around the text: the padding of the cell and the sort arrow of the title. */
    static final double COLUMN_MARGIN = 30;

    /** Room left on the right for the border and the vertical scroll bar of the table. */
    private static final double SCROLL_BAR_ROOM = 20;

    /**
     * Makes every column of the table as wide as its title and its longest
     * cell, so that no text is cut with «...», and lets the user scroll to
     * the right when the columns do not fit.
     *
     * <p>Why the resize policy changes: with CONSTRAINED_RESIZE_POLICY (the
     * one written in the FXML files) the columns must fit the width of the
     * table, so JavaFX shortens the texts and never shows the horizontal
     * scroll bar. With UNCONSTRAINED_RESIZE_POLICY each column keeps its own
     * width and the scroll bar appears as soon as they are wider than the
     * table. When there is room left, the last column takes it, so the table
     * still looks full as before.
     *
     * <p>The widths are computed again when the rows change (a reload, a
     * payment, a deleted period), because a longer text may arrive later, and
     * when the table changes width (the window is resized).
     */
    static <S> void fitColumnsToContent(TableView<S> table) {
        fitColumnsToContent(table, CELL_FONT);
    }

    /** As {@link #fitColumnsToContent(TableView)}, for a table whose cells are not all in {@link #CELL_FONT}. */
    static <S> void fitColumnsToContent(TableView<S> table, Font cellFont) {
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getItems().addListener((ListChangeListener<S>) change -> resizeColumns(table, cellFont));
        table.widthProperty().addListener((observable, before, now) -> resizeColumns(table, cellFont));
        resizeColumns(table, cellFont);
    }

    private static <S> void resizeColumns(TableView<S> table, Font cellFont) {
        double used = 0;
        for (TableColumn<S, ?> column : table.getColumns()) {
            double width = contentWidth(table, column, cellFont);
            column.setMinWidth(width);
            column.setPrefWidth(width);
            used += width;
        }
        // Room left over: it goes to the last column, so no empty strip
        // remains on the right. No room left: nothing to add, the user scrolls.
        double free = table.getWidth() - SCROLL_BAR_ROOM - used;
        if (free > 0 && !table.getColumns().isEmpty()) {
            TableColumn<S, ?> last = table.getColumns().get(table.getColumns().size() - 1);
            last.setPrefWidth(last.getPrefWidth() + free);
        }
    }

    /** The width the column needs: its title or its longest cell, whichever is wider, plus the margin. */
    private static <S> double contentWidth(TableView<S> table, TableColumn<S, ?> column, Font cellFont) {
        double widest = textWidth(column.getText(), HEADER_FONT);
        for (int row = 0; row < table.getItems().size(); row++) {
            Object cell = column.getCellData(row);
            if (cell != null) {
                widest = Math.max(widest, textWidth(cell.toString(), cellFont));
            }
        }
        return Math.ceil(widest + COLUMN_MARGIN);
    }

    /** Width in pixels of the text written with that font, without drawing it. */
    static double textWidth(String text, Font font) {
        Text measure = new Text();
        if (text != null) {
            measure.setText(text);
        }
        measure.setFont(font);
        return measure.getLayoutBounds().getWidth();
    }

    private static String firstInstalled(String... families) {
        for (String family : families) {
            if (Font.getFamilies().contains(family)) {
                return family;
            }
        }
        return Font.getDefault().getFamily();
    }

    /**
     * A double click on a full row of the table runs the action with the
     * object of that row; a single click or an empty row does nothing.
     */
    static <S> void onDoubleClick(TableView<S> table, Consumer<S> action) {
        table.setRowFactory(view -> {
            TableRow<S> row = new TableRow<>();
            row.setOnMouseClicked(click -> {
                //Solo il doppio clic con il tasto sinistro su una riga non vuota
                if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2 && !row.isEmpty()) {
                    action.accept(row.getItem());
                }
            });
            return row;
        });
    }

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

    /**
     * Gives an {@link Alert} the look of the other windows of the app (task
     * #182): no JavaFX icon, the confirming button green («primario») and the
     * cancelling one white («secondario»), as in the FXML files. Colours and
     * fonts are in stile.css, which the alert takes from its owner window.
     */
    static void applyStyle(Alert alert) {
        alert.setGraphic(null);
        for (ButtonType type : alert.getButtonTypes()) {
            Node button = alert.getDialogPane().lookupButton(type);
            // «Annulla» gets the secondary style, every other button the primary one.
            if (type.getButtonData().isCancelButton()) {
                button.getStyleClass().add("secondario");
            } else {
                button.getStyleClass().add("primario");
            }
        }
    }

    static void inform(Window owner, String header, String text) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(owner);
        alert.setTitle("Affittalo");
        alert.setHeaderText(header);
        alert.setContentText(text);
        applyStyle(alert);
        alert.showAndWait();
    }

    static boolean confirm(Window owner, String header, String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.initOwner(owner);
        alert.setTitle("Affittalo");
        alert.setHeaderText(header);
        applyStyle(alert);
        // showAndWait returns the button pressed, or nothing if the window is
        // closed with the X: only «OK» counts as a confirmation.
        Optional<ButtonType> pressed = alert.showAndWait();
        if (pressed.isPresent() && pressed.get() == ButtonType.OK) {
            return true;
        } else {
            return false;
        }
    }
}
