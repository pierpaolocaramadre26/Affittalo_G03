package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.AvailabilityService;
import it.unicas.se.affittalo.service.BookingService;
import it.unicas.se.affittalo.service.BookingSummary;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

/**
 * The «Richiedi noleggio» dialog with the two fixes of this branch:
 * the periods entered by the owner are shown, and the dates can be typed
 * «gg/mm/aaaa» as well as picked from the calendar.
 *
 * <p>The dialog is loaded from richiesta.fxml as the app does, with JavaFX
 * started by Monocle headless (no window, see CardListScreenTest); the two
 * services are Mockito stubs, so no database is needed.
 */
@DisplayName("Booking request dialog: owner's periods and typed dates")
class BookingRequestDialogTest {

    private static final long TIMEOUT_SECONDS = 10;

    /** "Today" for every test: 8 December 2026. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    private static final Clock CLOCK = Clock.fixed(
            TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());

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

    @Nested
    @DisplayName("periods of availability")
    class Periods {

        @Test
        @DisplayName("a table with the columns Dal, Al, Giorni, as in the «Disponibilità» screen")
        void columns() throws Exception {
            TableView<Availability> table = table(controller(karaoke(), List.of()));

            assertEquals(List.of("Dal", "Al", "Giorni"),
                    columnTitles(table));
        }

        @Test
        @DisplayName("one row per period, in date order, with dates gg/mm/aaaa and the number of days")
        void rows() throws Exception {
            Item karaoke = karaoke();
            BookingRequestController controller = controller(karaoke, List.of(
                    new Availability(karaoke, day(10), day(20)),
                    new Availability(karaoke, day(27), day(31))));
            TableView<Availability> table = table(controller);

            assertEquals(2, table.getItems().size());
            assertEquals(List.of("10/12/2026", "20/12/2026", "11 giorni"), row(table, 0));
            assertEquals(List.of("27/12/2026", "31/12/2026", "5 giorni"), row(table, 1));
        }

        @Test
        @DisplayName("a period already over is left out, one in progress is kept")
        void pastLeftOut() {
            Item karaoke = karaoke();
            Availability over = new Availability(karaoke, day(1), day(5));
            Availability endsToday = new Availability(karaoke, day(6), day(8));
            Availability future = new Availability(karaoke, day(15), day(18));

            assertEquals(List.of(endsToday, future),
                    BookingRequestController.bookablePeriods(List.of(over, endsToday, future), TODAY));
        }

        @Test
        @DisplayName("no period (or only past ones): the empty table shows a sentence")
        void none() throws Exception {
            TableView<Availability> table = table(controller(karaoke(), List.of()));

            assertTrue(table.getItems().isEmpty());
            assertEquals(BookingRequestController.NO_PERIODS, ((Label) table.getPlaceholder()).getText());
            assertEquals("Il proprietario non ha indicato periodi di disponibilità futuri",
                    BookingRequestController.NO_PERIODS);
        }

        @Test
        @DisplayName("database down: the message in the red box, the dialog still opens")
        void databaseDown() throws Exception {
            AvailabilityService availability = mock(AvailabilityService.class);
            when(availability.periodsOf(any())).thenThrow(new DatabaseUnavailableException(new RuntimeException()));
            BookingRequestController controller = new BookingRequestController(
                    mock(BookingService.class), availability, karaoke(), CLOCK);

            onFx(() -> Navigator.load(BookingRequestController.FXML_FILE, controller));

            Label formError = label(controller, "formError");
            assertTrue(formError.isVisible());
            assertFalse(formError.getText().isBlank());
        }
    }

    @Nested
    @DisplayName("dates typed with the keyboard")
    class TypedDates {

        @Test
        @DisplayName("the pickers are editable: the typed text is kept")
        void editable() throws Exception {
            BookingRequestController controller = controller(karaoke(), List.of());

            assertTrue(picker(controller, "startPicker").isEditable());
            assertTrue(picker(controller, "endPicker").isEditable());
        }

        @Test
        @DisplayName("a complete date becomes the value at once, and the summary is asked to the service")
        void typedDateIsTheValue() throws Exception {
            Item karaoke = karaoke();
            BookingService booking = mock(BookingService.class);
            when(booking.summary(any(), any(), any())).thenReturn(new BookingSummary(karaoke, day(10), day(12),
                    3, new BigDecimal("20.00"), new BigDecimal("60.00"), new BigDecimal("150.00"),
                    new BigDecimal("210.00")));
            BookingRequestController controller = new BookingRequestController(
                    booking, availability(List.of()), karaoke, CLOCK);
            onFx(() -> Navigator.load(BookingRequestController.FXML_FILE, controller));
            DatePicker start = picker(controller, "startPicker");
            DatePicker end = picker(controller, "endPicker");

            onFx(() -> {
                start.getEditor().setText("10/12/2026");
                end.getEditor().setText("12/12/2026");
                return null;
            });

            assertEquals(day(10), start.getValue());
            assertEquals(day(12), end.getValue());
            verify(booking).summary(karaoke, day(10), day(12));
            assertTrue(onFx(() -> label(controller, "totalLabel").getText()).contains("210"));
        }

        @Test
        @DisplayName("half a date does not change the value; emptying the field removes it")
        void partialAndEmpty() throws Exception {
            BookingRequestController controller = controller(karaoke(), List.of());
            DatePicker start = picker(controller, "startPicker");

            onFx(() -> {
                start.getEditor().setText("10/12/20");
                return null;
            });
            assertNull(start.getValue());

            onFx(() -> {
                start.getEditor().setText("10/12/2026");
                return null;
            });
            assertEquals(day(10), start.getValue());

            onFx(() -> {
                start.getEditor().setText("");
                return null;
            });
            assertNull(start.getValue());
        }

        @Test
        @DisplayName("a date chosen from the calendar is written «gg/mm/aaaa» (four-digit year)")
        void calendarDateWritten() throws Exception {
            BookingRequestController controller = controller(karaoke(), List.of());
            DatePicker start = picker(controller, "startPicker");

            assertEquals("05/01/2027", start.getConverter().toString(LocalDate.of(2027, 1, 5)));
        }

        @ParameterizedTest(name = "«{0}»")
        @CsvSource(delimiter = '|', textBlock = """
                15/12/2026  | 2026-12-15
                5/1/2027    | 2027-01-05
                ' 05/01/2027 ' | 2027-01-05
                29/02/2028  | 2028-02-29
                """)
        @DisplayName("on Enter or leaving the field, day and month with one or two digits are accepted")
        void converterReads(String text, String expected) {
            assertEquals(LocalDate.parse(expected), Forms.parseTypedDate(text));
        }

        @ParameterizedTest(name = "«{0}»")
        @ValueSource(strings = { "31/02/2027", "29/02/2027", "32/01/2027", "15/13/2026", "15-12-2026", "domani",
                "15/12/26" })
        @DisplayName("an impossible or badly written date is not a date")
        void wrongText(String text) throws Exception {
            assertNull(Forms.parseTypedDate(text));
            BookingRequestController controller = controller(karaoke(), List.of());
            DatePicker start = picker(controller, "startPicker");
            // JavaFX catches this exception and puts back the last valid date.
            assertThrows(DateTimeParseException.class, () -> start.getConverter().fromString(text));
        }
    }

    @Nested
    @DisplayName("size of the window")
    class WindowSize {

        @Test
        @DisplayName("the window grows by itself when the summary appears and shrinks back when it goes")
        void followsTheContent() throws Exception {
            Item karaoke = karaoke();
            BookingService booking = mock(BookingService.class);
            when(booking.summary(any(), any(), any())).thenReturn(new BookingSummary(karaoke, day(10), day(11),
                    2, new BigDecimal("20.00"), new BigDecimal("40.00"), new BigDecimal("150.00"),
                    new BigDecimal("190.00")));
            BookingRequestController controller = new BookingRequestController(booking, availability(List.of(
                    new Availability(karaoke, day(6), day(26)))), karaoke, CLOCK);

            // As Navigator.openBookingRequest does: a Stage that takes the size of its scene.
            Stage stage = onFx(() -> {
                Parent root = Navigator.load(BookingRequestController.FXML_FILE, controller);
                Stage window = new Stage();
                window.setScene(new Scene(root));
                window.show();
                return window;
            });
            try {
                double before = onFx(() -> stage.getHeight());

                onFx(() -> {
                    picker(controller, "startPicker").setValue(day(10));
                    picker(controller, "endPicker").setValue(day(11));
                    return null;
                });
                double withSummary = onFx(() -> stage.getHeight());
                assertTrue(withSummary > before, "the window should grow: " + before + " -> " + withSummary);
                // The whole content fits: nothing is squeezed (the table keeps its height).
                assertEquals(onFx(() -> stage.getScene().getRoot().prefHeight(stage.getScene().getWidth())),
                        onFx(() -> stage.getScene().getHeight()), 1.0);

                onFx(() -> {
                    picker(controller, "endPicker").setValue(null);
                    return null;
                });
                assertEquals(before, onFx(() -> stage.getHeight()), 1.0);
            } finally {
                onFx(() -> {
                    stage.close();
                    return null;
                });
            }
        }
    }

    // =================================================================== helpers

    private static BookingRequestController controller(Item item, List<Availability> periods) throws Exception {
        BookingRequestController controller = new BookingRequestController(
                mock(BookingService.class), availability(periods), item, CLOCK);
        onFx(() -> Navigator.load(BookingRequestController.FXML_FILE, controller));
        return controller;
    }

    private static AvailabilityService availability(List<Availability> periods) {
        AvailabilityService availability = mock(AvailabilityService.class);
        when(availability.periodsOf(any())).thenReturn(periods);
        return availability;
    }

    private static Item karaoke() {
        City aprilia = new City("Aprilia", "LT", new BigDecimal("41.594000"), new BigDecimal("12.654000"));
        User chiara = new User("Chiara", "Romano", "chiara@example.com", "hash", aprilia);
        ReflectionTestUtils.setField(chiara, "id", 7L);
        Item item = new Item("Karaoke completo con schermo", "Impianto karaoke", new BigDecimal("20.00"),
                new BigDecimal("150.00"), chiara, new Category("Feste ed eventi"), aprilia);
        ReflectionTestUtils.setField(item, "id", 11L);
        return item;
    }

    private static LocalDate day(int dayOfDecember) {
        return LocalDate.of(2026, 12, dayOfDecember);
    }

    @SuppressWarnings("unchecked")
    private static TableView<Availability> table(BookingRequestController controller) {
        return (TableView<Availability>) ReflectionTestUtils.getField(controller, "periodTable");
    }

    /** The titles of the columns, from left to right. */
    private static List<String> columnTitles(TableView<Availability> table) {
        List<String> titles = new ArrayList<>();
        for (TableColumn<Availability, ?> column : table.getColumns()) {
            titles.add(column.getText());
        }
        return titles;
    }

    /** The three cells of a row, as the table shows them. */
    private static List<String> row(TableView<Availability> table, int index) {
        List<String> cells = new ArrayList<>();
        for (TableColumn<Availability, ?> column : table.getColumns()) {
            cells.add(String.valueOf(column.getCellData(index)));
        }
        return cells;
    }

    private static Label label(BookingRequestController controller, String name) {
        return (Label) ReflectionTestUtils.getField(controller, name);
    }

    private static DatePicker picker(BookingRequestController controller, String name) {
        return (DatePicker) ReflectionTestUtils.getField(controller, name);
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
