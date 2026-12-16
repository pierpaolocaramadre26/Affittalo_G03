package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

/**
 * {@link Forms#fitColumnsToContent}: no title and no cell cut with «...»,
 * and a horizontal scroll bar when the columns do not fit in the table.
 *
 * <p>The table is a real JavaFX TableView, laid out in a Stage by Monocle
 * headless (no window on the screen, see CardListScreenTest). The rows are
 * plain strings: what matters here is the length of the text, not the model.
 */
@DisplayName("Tables: columns as wide as their text, horizontal scroll if needed")
class TableColumnsFitTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final String LONG_TEXT =
            "Pagato il 12/12/2026 · ti sarà versato alla conclusione del noleggio";

    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            // Another test class started JavaFX in this JVM: it can only start once.
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("every column is at least as wide as its title and its longest cell")
    void noTextCut() throws Exception {
        TableView<String> table = onFx(() -> table(List.of("Trapano", LONG_TEXT)));

        for (TableColumn<String, ?> column : table.getColumns()) {
            assertTrue(column.getMinWidth() >= Forms.textWidth(LONG_TEXT, Forms.CELL_FONT) + Forms.COLUMN_MARGIN, column.getText());
        }
    }

    @Test
    @DisplayName("rows loaded later (a reload) make the columns wider again")
    void followsTheRows() throws Exception {
        TableView<String> table = onFx(() -> table(List.of("Trapano")));
        double before = table.getColumns().get(0).getMinWidth();

        onFx(() -> table.getItems().setAll(LONG_TEXT));

        assertTrue(table.getColumns().get(0).getMinWidth() > before);
    }

    @Test
    @DisplayName("columns wider than the table: the horizontal scroll bar appears")
    void scrollsWhenTooWide() throws Exception {
        assertTrue(onFx(() -> horizontalBarShown(table(List.of(LONG_TEXT)), 400)));
    }

    @Test
    @DisplayName("short texts in a wide table: no scroll bar, the last column fills the width")
    void fillsWhenThereIsRoom() throws Exception {
        TableView<String> table = onFx(() -> table(List.of("Trapano")));

        assertFalse(onFx(() -> horizontalBarShown(table, 900)));
        double columns = 0;
        for (TableColumn<String, ?> column : table.getColumns()) {
            columns += column.getWidth();
        }
        assertEquals(900, columns, 30);
    }

    @Test
    @DisplayName("the FXML policy is replaced: a constrained table would never scroll")
    void unconstrained() throws Exception {
        assertEquals(TableView.UNCONSTRAINED_RESIZE_POLICY,
                onFx(() -> table(List.of("Trapano"))).getColumnResizePolicy());
    }

    // =================================================================== helpers

    /** Two columns that both show the row's text, with the policy written in every FXML of the app. */
    private static TableView<String> table(List<String> rows) {
        TableView<String> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        for (String title : List.of("Oggetto", "Pagamento")) {
            TableColumn<String, String> column = new TableColumn<>(title);
            column.setCellValueFactory(row -> new ReadOnlyStringWrapper(row.getValue()));
            table.getColumns().add(column);
        }
        table.getItems().setAll(rows);
        Forms.fitColumnsToContent(table);
        return table;
    }

    /** Lays the table out in a Stage of that width and tells whether the horizontal bar is visible. */
    private static boolean horizontalBarShown(TableView<String> table, double width) {
        Stage stage = new Stage();
        stage.setScene(new Scene(table, width, 300));
        stage.show();
        table.applyCss();
        table.layout();
        boolean shown = false;
        for (Node node : table.lookupAll(".scroll-bar")) {
            if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.HORIZONTAL && bar.isVisible()) {
                shown = true;
            }
        }
        stage.close();
        return shown;
    }

    /** Runs the code on the JavaFX thread, as the app does, and returns its result. */
    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
