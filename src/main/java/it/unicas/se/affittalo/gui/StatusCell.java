package it.unicas.se.affittalo.gui;

import it.unicas.se.affittalo.model.Booking;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;

/**
 * Task #216: the column «Stato» of the requests shows its text inside a
 * coloured pill, one colour per status. Only the look changes: the value of
 * the column is still the text written by {@code describeRowStatus}.
 */
final class StatusCell extends TableCell<Booking, String> {

    @Override
    protected void updateItem(String text, boolean empty) {
        super.updateItem(text, empty);
        Booking booking = rowBooking();
        if (empty || text == null || booking == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        Label pill = new Label(text);
        pill.getStyleClass().addAll(MyRequestsController.PILL_STYLE,
                MyRequestsController.statusStyle(booking.getStatus()));
        setText(null);
        setGraphic(pill);
    }

    // Read from the list of the table, not from the row: when the cell is
    // updated, the row may still hold the booking it showed before.
    private Booking rowBooking() {
        if (getTableView() == null) {
            return null;
        }
        int index = getIndex();
        if (index < 0 || index >= getTableView().getItems().size()) {
            return null;
        }
        return getTableView().getItems().get(index);
    }
}
