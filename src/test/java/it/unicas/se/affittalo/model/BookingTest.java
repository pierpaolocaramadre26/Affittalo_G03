package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The rules of {@link Booking} and the labels of {@link BookingStatus}
 * (user story #96), without Spring and without a database.
 */
@DisplayName("Booking")
class BookingTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);
    private static final User LUCIA = new User("Lucia", "Bianchi", "lucia@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);

    private static final LocalDate MAY_5 = LocalDate.of(2027, 5, 5);
    private static final LocalDate MAY_7 = LocalDate.of(2027, 5, 7);

    private static Item drill(String price) {
        return new Item("Trapano Bosch", null, new BigDecimal(price), new BigDecimal("30.00"), MARIO, DIY, CASSINO);
    }

    @Test
    @DisplayName("a new booking is PENDING («In attesa»), has a request time and copies price and deposit")
    void newBooking() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals("In attesa", booking.getStatus().getLabel());
        assertNotNull(booking.getRequestedAt());
        assertEquals(new BigDecimal("8.50"), booking.getPricePerDay());
        assertEquals(new BigDecimal("30.00"), booking.getDeposit());
        assertEquals(LUCIA, booking.getRenter());
    }

    @ParameterizedTest(name = "from {0} to {1}: {2} days, total {3}")
    @CsvSource({
            "2027-05-05, 2027-05-05, 1, 8.50",
            "2027-05-05, 2027-05-07, 3, 25.50",
            "2027-05-30, 2027-06-02, 4, 34.00",
    })
    @DisplayName("total = price per day × days, both dates included, deposit excluded")
    void total(LocalDate start, LocalDate end, long days, String total) {
        Booking booking = new Booking(drill("8.50"), LUCIA, start, end);

        assertEquals(days, booking.getDays());
        assertEquals(new BigDecimal(total), booking.getTotal());
    }

    @Test
    @DisplayName("confirm() turns a PENDING booking into CONFIRMED («Confermata»), task #101")
    void confirmPending() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        booking.confirm();

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("Confermata", booking.getStatus().getLabel());
    }

    @Test
    @DisplayName("a booking that is no longer PENDING cannot be confirmed again")
    void confirmTwiceIsRefused() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        booking.confirm();

        assertThrows(IllegalStateException.class, () -> booking.confirm());
    }

    @Test
    @DisplayName("a confirmed booking can be concluded: COMPLETED («Conclusa»), task #168")
    void completeConfirmed() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        booking.confirm();

        booking.complete();

        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
        assertEquals("Conclusa", booking.getStatus().getLabel());
    }

    @Test
    @DisplayName("a request still PENDING, or a rental already concluded, cannot be concluded (#168)")
    void completeIsRefusedOutsideARental() {
        Booking pending = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        assertThrows(IllegalStateException.class, () -> pending.complete());
        assertEquals(BookingStatus.PENDING, pending.getStatus());

        Booking rejected = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        rejected.reject();
        assertThrows(IllegalStateException.class, () -> rejected.complete());

        Booking concluded = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        concluded.confirm();
        concluded.complete();
        assertThrows(IllegalStateException.class, () -> concluded.complete());
    }

    @Test
    @DisplayName("inverted dates are refused: the booking cannot even be created")
    void invertedDatesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Booking(drill("8.50"), LUCIA, MAY_7, MAY_5));
    }

    @Test
    @DisplayName("null item, renter or dates are refused")
    void nullsAreRefused() {
        Item drill = drill("8.50");
        assertThrows(IllegalArgumentException.class, () -> new Booking(null, LUCIA, MAY_5, MAY_7));
        assertThrows(IllegalArgumentException.class, () -> new Booking(drill, null, MAY_5, MAY_7));
        assertThrows(IllegalArgumentException.class, () -> new Booking(drill, LUCIA, null, MAY_7));
        assertThrows(IllegalArgumentException.class, () -> new Booking(drill, LUCIA, MAY_5, null));
    }

    @Test
    @DisplayName("a total that does not fit in DECIMAL(8,2) is refused")
    void tooLargeTotalIsRefused() {
        // 999,999.99 € a day for two days: 1,999,999.98 €, more than DECIMAL(8,2) can hold.
        assertThrows(IllegalArgumentException.class,
                () -> new Booking(drill("999999.99"), LUCIA, MAY_5, MAY_5.plusDays(1)));
    }

    @ParameterizedTest(name = "{0} is shown as «{1}»")
    @CsvSource({
            "PENDING, In attesa",
            "CONFIRMED, Confermata",
            "REJECTED, Rifiutata",
            "IN_PROGRESS, In corso",
            "COMPLETED, Conclusa",
            "CANCELLED, Annullata",
    })
    @DisplayName("each status has its Italian label")
    void labels(BookingStatus status, String label) {
        assertEquals(label, status.getLabel());
    }

    @Test
    @DisplayName("there are exactly six statuses")
    void sixStatuses() {
        assertEquals(6, BookingStatus.values().length);
    }

    // ---------------------------------------------------------------------
    // confirm(BigDecimal): the agreed price (task #200, user story #154)
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("confirm(prezzo) con un prezzo più basso: CONFIRMED, prezzo concordato, totale ricalcolato, cauzione uguale")
    void confirmWithLowerPrice() {
        // From 5 to 7 May: 3 days at 8.50, total 25.50.
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        booking.confirm(new BigDecimal("6.00"));

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(new BigDecimal("6.00"), booking.getPricePerDay());
        assertEquals(new BigDecimal("18.00"), booking.getTotal());
        assertEquals(new BigDecimal("30.00"), booking.getDeposit());
    }

    @Test
    @DisplayName("confirm(prezzo) con lo stesso prezzo della richiesta: il totale non cambia")
    void confirmWithSamePrice() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        booking.confirm(new BigDecimal("8.5"));

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(0, new BigDecimal("25.50").compareTo(booking.getTotal()));
    }

    @ParameterizedTest(name = "agreed price {0} is refused")
    @CsvSource({ "0", "-1", "8.51", "100", "6.005" })
    @DisplayName("confirm(prezzo): zero, negativo, sopra la richiesta o con più di due decimali → nulla cambia")
    void confirmWithWrongPriceIsRefused(String price) {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        assertThrows(IllegalArgumentException.class, () -> booking.confirm(new BigDecimal(price)));

        // The request is still as it was.
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(new BigDecimal("8.50"), booking.getPricePerDay());
        assertEquals(new BigDecimal("25.50"), booking.getTotal());
    }

    @Test
    @DisplayName("confirm(null) is refused")
    void confirmWithNullPriceIsRefused() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);

        assertThrows(IllegalArgumentException.class, () -> booking.confirm(null));
        assertEquals(BookingStatus.PENDING, booking.getStatus());
    }

    @Test
    @DisplayName("confirm(prezzo) on a booking no longer PENDING is refused and the price does not change")
    void confirmWithPriceTwiceIsRefused() {
        Booking booking = new Booking(drill("8.50"), LUCIA, MAY_5, MAY_7);
        booking.confirm();

        assertThrows(IllegalStateException.class, () -> booking.confirm(new BigDecimal("6.00")));
        assertEquals(new BigDecimal("8.50"), booking.getPricePerDay());
    }
}
