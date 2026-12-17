package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The automatic conclusion of a rental (Taiga task #204, user story #155):
 * {@link BookingService#completeOverdue(LocalDate)} written in task #203.
 *
 * <p>The cases are the ones listed in the task, with a fixed «today»:
 * <ul>
 *   <li>a CONFIRMED rental ended 15 days ago becomes COMPLETED;</li>
 *   <li>one ended exactly 14 days ago stays CONFIRMED;</li>
 *   <li>old PENDING requests are not touched.</li>
 * </ul>
 *
 * <p>On H2 and not with mocks: which bookings are «more than 14 days» old is
 * decided by the query {@code findByStatusAndEndDateBefore} of
 * BookingRepository, so a mock would prove nothing about the limit of 14
 * days. As in {@link BookingAcceptRejectH2Test}, the transaction of the test
 * is switched off ({@code NOT_SUPPORTED}): what the service commits is really
 * in the database, every check reads it again with {@link #reload(Booking)},
 * and {@link #cleanUp()} deletes it by hand.
 *
 * <p>The day is passed to completeOverdue as a parameter, so the test does
 * not depend on the day it is run. The bookings are saved straight into the
 * repository and not with {@code request()}, which would refuse dates in the
 * past.
 */
@DataJpaTest
@Import({ BookingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("BookingService.completeOverdue: automatic conclusion after 14 days")
class CompleteOverdueH2Test {

    /** The «today» given to completeOverdue: 20 December, as in its Javadoc. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private ItemRepository items;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    /** The renter of every booking. */
    private User laura;

    /** Mario's listing, the one the bookings are for. */
    private Item drill;

    @BeforeEach
    void setUp() {
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = categories.save(new Category("Fai da te"));
        User mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        laura = users.save(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
        drill = items.save(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20"), mario, diy, cassino));
    }

    @AfterEach
    void cleanUp() {
        // Children before parents, because of the foreign keys.
        bookings.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("a confirmed rental ended 15 days ago becomes COMPLETED, with the date in depositReturnedAt")
    void endedFifteenDaysAgoIsCompleted() {
        // Ended on 5 December: 15 days before 20 December.
        Booking booking = paidRentalEndingOn(TODAY.minusDays(15));

        int completed = bookingService.completeOverdue(TODAY);

        Booking stored = reload(booking);
        assertEquals(1, completed, "completeOverdue tells how many bookings it concluded");
        assertEquals(BookingStatus.COMPLETED, stored.getStatus());
        // It was paid, so the deposit and the payment are settled (criterion 12).
        assertNotNull(stored.getDepositReturnedAt());
    }

    @Test
    @DisplayName("a confirmed rental ended exactly 14 days ago stays CONFIRMED")
    void endedExactlyFourteenDaysAgoStaysConfirmed() {
        // Ended on 6 December: exactly 14 days, not «more than 14» (criterion 9).
        Booking booking = paidRentalEndingOn(TODAY.minusDays(BookingService.AUTO_COMPLETE_DAYS));

        int completed = bookingService.completeOverdue(TODAY);

        Booking stored = reload(booking);
        assertEquals(0, completed);
        assertEquals(BookingStatus.CONFIRMED, stored.getStatus());
        assertNull(stored.getDepositReturnedAt(), "a rental still open has no money settled");
    }

    @Test
    @DisplayName("old PENDING requests are not touched")
    void oldPendingNotTouched() {
        // A request never answered, whose dates ended a month ago.
        LocalDate end = TODAY.minusDays(30);
        Booking request = bookings.save(new Booking(drill, laura, end.minusDays(2), end));

        int completed = bookingService.completeOverdue(TODAY);

        // Only a CONFIRMED booking became a rental and can be concluded.
        assertEquals(0, completed);
        assertEquals(BookingStatus.PENDING, reload(request).getStatus());
    }

    @Test
    @DisplayName("a rental with only one confirmation is concluded too")
    void rentalWithOneConfirmationIsCompleted() {
        // The owner confirmed while the rental was running, the renter never did.
        LocalDate end = TODAY.minusDays(15);
        Booking booking = new Booking(drill, laura, end.minusDays(2), end);
        booking.confirm();
        booking.pay();
        booking.confirmEndByOwner(end);
        booking = bookings.save(booking);

        bookingService.completeOverdue(TODAY);

        // «Se manca anche una sola conferma ...» (criterion 9).
        Booking stored = reload(booking);
        assertEquals(BookingStatus.COMPLETED, stored.getStatus());
        assertFalse(stored.isRenterConfirmedEnd(), "the missing confirmation is not invented");
    }

    /**
     * A booking of the drill by Laura, three days long, ending on the given
     * day, confirmed and paid as in the application: created PENDING, then
     * {@link Booking#confirm()} and {@link Booking#pay()}.
     */
    private Booking paidRentalEndingOn(LocalDate end) {
        Booking booking = new Booking(drill, laura, end.minusDays(2), end);
        booking.confirm();
        booking.pay();
        return bookings.save(booking);
    }

    /** The booking as it is now in the database, not the copy held by the test. */
    private Booking reload(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow();
    }
}
