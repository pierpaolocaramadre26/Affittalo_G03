package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@link Booking#cancel()} (task #211, user story #161, criterion 8). */
@DisplayName("Booking.cancel")
class BookingCancelTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com", HASH, CASSINO);
    private static final User LUCIA = new User("Lucia", "Bianchi", "lucia@example.com", HASH, CASSINO);

    private static Booking request() {
        Item drill = new Item("Trapano Bosch", null, new BigDecimal("8.50"), new BigDecimal("30.00"),
                MARIO, DIY, CASSINO);
        return new Booking(drill, LUCIA, LocalDate.of(2027, 5, 5), LocalDate.of(2027, 5, 7));
    }

    @Test
    @DisplayName("una richiesta in attesa diventa «Annullata»")
    void pending() {
        Booking booking = request();

        booking.cancel();

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals("Annullata", booking.getStatus().getLabel());
    }

    @Test
    @DisplayName("una prenotazione confermata diventa «Annullata»")
    void confirmed() {
        Booking booking = request();
        booking.confirm();

        booking.cancel();

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
    }

    @Test
    @DisplayName("una richiesta rifiutata non si può annullare")
    void rejected() {
        Booking booking = request();
        booking.reject();

        assertThrows(IllegalStateException.class, booking::cancel);
        assertEquals(BookingStatus.REJECTED, booking.getStatus());
    }

    @Test
    @DisplayName("una prenotazione conclusa non si può annullare")
    void completed() {
        Booking booking = request();
        booking.confirm();
        booking.complete();

        assertThrows(IllegalStateException.class, booking::cancel);
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());
    }

    @Test
    @DisplayName("annullare due volte non è ammesso")
    void twice() {
        Booking booking = request();
        booking.cancel();

        assertThrows(IllegalStateException.class, booking::cancel);
    }
}
