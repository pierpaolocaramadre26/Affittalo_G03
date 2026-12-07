package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
import it.unicas.se.affittalo.error.AvailabilityException;
import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

@DataJpaTest
@Import({ BookingService.class, AvailabilityService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Booking rules on H2")
class BookingRulesH2Test {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private BookingService bookingService;

    @Autowired
    private AvailabilityService availabilityService;

    @Autowired
    private AuthService auth;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private AvailabilityRepository availabilities;

    @Autowired
    private ItemRepository items;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    private LocalDate today;
    private User mario;
    private User laura;
    private Item drill;

    @BeforeEach
    void setUp() throws AvailabilityException {
        today = LocalDate.now();
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        laura = users.save(new User("Laura", "Bianchi", "laura@example.com", HASH, cassino));
        drill = items.save(new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20"), mario, diy, cassino));

        auth.signIn(mario);
        availabilityService.add(drill, today.plusDays(1), today.plusDays(10));
        auth.signIn(laura);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        bookings.deleteAll();
        availabilities.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("a valid request is saved as pending with its total")
    void requestIsSaved() throws BookingException {
        Booking booking = bookingService.request(drill, today.plusDays(2), today.plusDays(4));

        assertNotNull(booking.getId());
        assertEquals(1, bookings.count());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(0, new BigDecimal("25.50").compareTo(booking.getTotal()));
        assertEquals(1, bookingService.myBookings().size());
    }

    @Test
    @DisplayName("one day in common with a confirmed booking is refused")
    void overlapWithConfirmedRefused() throws BookingException {
        Booking first = bookingService.request(drill, today.plusDays(2), today.plusDays(4));
        first.confirm();
        bookings.save(first);

        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.request(drill, today.plusDays(4), today.plusDays(6)));

        assertEquals("Date già prenotate", error.getMessage());
        assertEquals(1, bookings.count());
        assertEquals(1, bookingService.bookedPeriods(drill).size());
    }

    @Test
    @DisplayName("overlapping only a pending booking is accepted")
    void overlapWithPendingAccepted() throws BookingException {
        bookingService.request(drill, today.plusDays(2), today.plusDays(4));
        bookingService.request(drill, today.plusDays(4), today.plusDays(6));

        assertEquals(2, bookings.count());
        assertEquals(0, bookingService.bookedPeriods(drill).size());
    }

    @Test
    @DisplayName("the summary of 3 days adds the deposit to the rental")
    void summaryOnH2() throws BookingException {
        BookingSummary summary = bookingService.summary(drill, today.plusDays(1), today.plusDays(3));

        assertEquals(3, summary.days());
        assertEquals(0, new BigDecimal("25.50").compareTo(summary.rentalTotal()));
        assertEquals(0, new BigDecimal("45.50").compareTo(summary.totalToPay()));
        assertEquals(0, bookings.count());
    }

    @Test
    @DisplayName("dates outside the availability are refused")
    void outsideAvailabilityRefused() {
        BookingException error = assertThrows(BookingException.class,
                () -> bookingService.request(drill, today.plusDays(9), today.plusDays(12)));

        assertEquals("L'oggetto non è disponibile in queste date", error.getMessage());
        assertEquals(0, bookings.count());
    }

    @Test
    @DisplayName("an overlapping availability period is refused")
    void overlappingAvailabilityRefused() {
        auth.signIn(mario);

        AvailabilityException error = assertThrows(AvailabilityException.class,
                () -> availabilityService.add(drill, today.plusDays(10), today.plusDays(15)));

        assertEquals(AvailabilityService.OVERLAPPING, error.getMessage());
        assertEquals(1, availabilities.count());
    }
}
