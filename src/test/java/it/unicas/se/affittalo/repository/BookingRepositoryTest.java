package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.BookingService;

/**
 * BookingRepository on an in-memory H2 database (Taiga task #121,
 * user story #14, base for criteria 5, 9 and 10).
 *
 * <p>Done when a test on H2 saves a booking, finds it again by renter and
 * finds the overlap: see {@link #savesFindsByRenterAndFindsTheOverlap()}.
 * The other tests check the two methods of the task one case at a time.
 *
 * <p>The overlap query is {@link BookingRepository#existsOverlapping}: it
 * takes the statuses that count, so "the CONFIRMED bookings" of the task is
 * the call with {@code Set.of(CONFIRMED)}. {@link BookingService} calls it
 * with {@link BookingService#BLOCKING_STATUSES} (CONFIRMED and IN_PROGRESS):
 * both calls are tested. Same rule as the availabilities (task #105): both
 * ends are included, so one shared day is an overlap and two bookings that
 * only touch (10 and 11) are not.
 *
 * <p>{@link Booking} can only go from PENDING to CONFIRMED in Java, so the
 * other statuses and a chosen {@code requested_at} are written with a small
 * native UPDATE, only here in the test.
 *
 * <p>{@code @DataJpaTest} rolls back every test, so each starts from empty tables.
 */
@DataJpaTest
@DisplayName("BookingRepository on H2 (task #121)")
class BookingRepositoryTest {

    private static final Set<BookingStatus> ONLY_CONFIRMED = EnumSet.of(BookingStatus.CONFIRMED);

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;
    private User luigi;
    private User anna;
    private Item drill;
    private Item ladder;

    /** Shortcut for "the given day of December 2026", to keep the tests readable. */
    private static LocalDate december(int day) {
        return LocalDate.of(2026, 12, day);
    }

    @BeforeEach
    void setUp() {
        City cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = entityManager.persist(new Category("Fai da te"));
        mario = savedUser("Mario", "mario@example.com", cassino);   // owner of the items
        luigi = savedUser("Luigi", "luigi@example.com", cassino);   // renter
        anna = savedUser("Anna", "anna@example.com", cassino);      // another renter
        drill = entityManager.persist(
                new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino));
        ladder = entityManager.persist(
                new Item("Scala", null, new BigDecimal("5.00"), new BigDecimal("20.00"), mario, diy, cassino));
    }

    private User savedUser(String firstName, String email, City city) {
        return entityManager.persist(new User(firstName, "Rossi", email,
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", city));
    }

    /** A booking saved as PENDING, as the service does with a new request. */
    private Booking savedPending(Item item, User renter, LocalDate start, LocalDate end) {
        return bookings.save(new Booking(item, renter, start, end));
    }

    /** A booking saved as CONFIRMED, as the demo data does. */
    private Booking savedConfirmed(Item item, User renter, LocalDate start, LocalDate end) {
        Booking booking = new Booking(item, renter, start, end);
        booking.confirm();
        return bookings.save(booking);
    }

    /** A booking in any status: Java only allows PENDING to CONFIRMED, so the rest is set with SQL. */
    private Booking savedWithStatus(Item item, User renter, LocalDate start, LocalDate end, BookingStatus status) {
        Booking booking = savedPending(item, renter, start, end);
        entityManager.flush();
        entityManager.getEntityManager()
                .createNativeQuery("UPDATE bookings SET status = ?1 WHERE id = ?2")
                .setParameter(1, status.name())
                .setParameter(2, booking.getId())
                .executeUpdate();
        return booking;
    }

    /** Sets a chosen request time, so the order does not depend on how fast the test runs. */
    private void setRequestedAt(Booking booking, LocalDateTime when) {
        entityManager.flush();
        entityManager.getEntityManager()
                .createNativeQuery("UPDATE bookings SET requested_at = ?1 WHERE id = ?2")
                .setParameter(1, when)
                .setParameter(2, booking.getId())
                .executeUpdate();
    }

    /** Writes the pending INSERTs and empties Hibernate's memory: the next read really hits the database. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    // ------------------------------------------------------------------
    // The "done when" of the task, in one test
    // ------------------------------------------------------------------

    @Test
    @DisplayName("saves a booking, finds it again by renter and finds the overlap")
    void savesFindsByRenterAndFindsTheOverlap() {
        Booking saved = savedConfirmed(drill, luigi, december(10), december(12));
        flushAndClear();

        // Found again by renter, read from the database and not from Hibernate's memory.
        List<Booking> found = bookings.findByRenterIdOrderByRequestedAtDesc(luigi.getId());
        assertEquals(1, found.size());
        Booking read = found.get(0);
        assertEquals(saved.getId(), read.getId());
        assertEquals(luigi.getId(), read.getRenter().getId());
        assertEquals(drill.getId(), read.getItem().getId());
        assertEquals(december(10), read.getStartDate());
        assertEquals(december(12), read.getEndDate());
        assertEquals(BookingStatus.CONFIRMED, read.getStatus());
        // 3 days x 8.50: the copied price and the total survive the round trip.
        assertEquals(0, new BigDecimal("25.50").compareTo(read.getTotal()));
        // The @EntityGraph brings the item with its city and owner, ready for the "my bookings" screen.
        assertEquals("Trapano", read.getItem().getTitle());
        assertEquals("Cassino", read.getItem().getCity().getName());
        assertEquals(mario.getId(), read.getItem().getOwner().getId());

        // 12 - 14 overlaps 10 - 12 (day 12 is shared).
        assertTrue(bookings.existsOverlapping(drill.getId(), december(12), december(14), ONLY_CONFIRMED));
    }

    // ------------------------------------------------------------------
    // findByRenterIdOrderByRequestedAtDesc
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("findByRenterIdOrderByRequestedAtDesc")
    class FindByRenter {

        @Test
        @DisplayName("returns the bookings from the newest request to the oldest")
        void newestRequestFirst() {
            // Saved in an order that is neither the order of the dates nor of the requests.
            Booking middle = savedPending(drill, luigi, december(1), december(2));
            Booking oldest = savedPending(ladder, luigi, december(20), december(21));
            Booking newest = savedPending(drill, luigi, december(10), december(11));
            setRequestedAt(oldest, LocalDateTime.of(2026, 11, 1, 9, 0));
            setRequestedAt(middle, LocalDateTime.of(2026, 11, 15, 9, 0));
            setRequestedAt(newest, LocalDateTime.of(2026, 11, 30, 9, 0));
            flushAndClear();

            List<Long> ids = new ArrayList<>();
            for (Booking booking : bookings.findByRenterIdOrderByRequestedAtDesc(luigi.getId())) {
                ids.add(booking.getId());
            }
            assertEquals(List.of(newest.getId(), middle.getId(), oldest.getId()), ids);
        }

        @Test
        @DisplayName("returns only the bookings of the given renter")
        void onlyTheGivenRenter() {
            savedPending(drill, luigi, december(1), december(2));
            savedPending(drill, anna, december(5), december(6));
            savedConfirmed(ladder, luigi, december(10), december(11));
            flushAndClear();

            List<Booking> luigiBookings = bookings.findByRenterIdOrderByRequestedAtDesc(luigi.getId());
            assertEquals(2, luigiBookings.size());
            for (Booking booking : luigiBookings) {
                assertEquals(luigi.getId(), booking.getRenter().getId());
            }

            assertEquals(1, bookings.findByRenterIdOrderByRequestedAtDesc(anna.getId()).size());
        }

        @Test
        @DisplayName("returns the bookings in every status, not only the confirmed ones")
        void everyStatus() {
            savedPending(drill, luigi, december(1), december(2));
            savedConfirmed(drill, luigi, december(5), december(6));
            savedWithStatus(ladder, luigi, december(10), december(11), BookingStatus.REJECTED);
            savedWithStatus(ladder, luigi, december(15), december(16), BookingStatus.CANCELLED);
            flushAndClear();

            Set<BookingStatus> statuses = EnumSet.noneOf(BookingStatus.class);
            for (Booking booking : bookings.findByRenterIdOrderByRequestedAtDesc(luigi.getId())) {
                statuses.add(booking.getStatus());
            }
            assertEquals(EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED,
                    BookingStatus.REJECTED, BookingStatus.CANCELLED), statuses);
        }

        @Test
        @DisplayName("the owner of the items is not a renter: empty list (not null)")
        void emptyListForUserWithoutBookings() {
            savedConfirmed(drill, luigi, december(1), december(2));
            flushAndClear();

            assertEquals(List.of(), bookings.findByRenterIdOrderByRequestedAtDesc(mario.getId()));
        }
    }

    // ------------------------------------------------------------------
    // existsOverlapping
    // ------------------------------------------------------------------

    /**
     * One confirmed booking of the drill, 10 - 20 December, and the dates we ask about:
     *
     * <pre>
     *   day        5 . . . 9 10 . . . . . . . . . 20 21 . . 25
     *   confirmed         [=========================]
     * </pre>
     */
    @Nested
    @DisplayName("existsOverlapping, with a CONFIRMED booking 10 - 20 December")
    class ExistsOverlapping {

        @BeforeEach
        void confirmedBooking() {
            savedConfirmed(drill, luigi, december(10), december(20));
            flushAndClear();
        }

        @ParameterizedTest(name = "{0} - {1}: {2}")
        @DisplayName("dates that share at least one day overlap")
        @CsvSource({
                "10, 20, same dates",
                " 5, 15, starts before and ends inside",
                "15, 25, starts inside and ends after",
                "12, 18, contained in the booking",
                " 5, 25, contains the booking",
                " 5, 10, ends on the first day (one shared day)",
                "20, 25, starts on the last day (one shared day)",
                "15, 15, a single day inside",
        })
        void overlapping(int start, int end, String description) {
            assertTrue(bookings.existsOverlapping(drill.getId(), december(start), december(end), ONLY_CONFIRMED),
                    description);
        }

        @ParameterizedTest(name = "{0} - {1}: {2}")
        @DisplayName("dates that share no day do not overlap")
        @CsvSource({
                " 1,  9, ends the day before (adjacent)",
                "21, 25, starts the day after (adjacent)",
                " 1,  5, completely before",
                "25, 31, completely after",
        })
        void notOverlapping(int start, int end, String description) {
            assertFalse(bookings.existsOverlapping(drill.getId(), december(start), december(end), ONLY_CONFIRMED),
                    description);
        }

        @Test
        @DisplayName("a booking of another item never overlaps, even with the same dates")
        void otherItemDoesNotCount() {
            assertFalse(bookings.existsOverlapping(ladder.getId(), december(10), december(20), ONLY_CONFIRMED));
        }

        @Test
        @DisplayName("who the renter is does not matter: the item is busy for everybody")
        void renterDoesNotMatter() {
            // The query has no renter: Anna asking for the same dates finds the overlap too.
            assertTrue(bookings.existsOverlapping(drill.getId(), december(12), december(13), ONLY_CONFIRMED));
        }

        @Test
        @DisplayName("with several bookings, finds the overlap with any of them, not only the first")
        void severalBookings() {
            savedConfirmed(drill, anna, december(1), december(3));
            savedConfirmed(drill, anna, december(25), december(31));
            flushAndClear();

            // Free gaps between the three bookings: 4 - 9 and 21 - 24.
            assertFalse(bookings.existsOverlapping(drill.getId(), december(4), december(9), ONLY_CONFIRMED));
            assertFalse(bookings.existsOverlapping(drill.getId(), december(21), december(24), ONLY_CONFIRMED));
            // Touches only the last booking.
            assertTrue(bookings.existsOverlapping(drill.getId(), december(24), december(26), ONLY_CONFIRMED));
        }
    }

    // ------------------------------------------------------------------
    // existsOverlapping and the status of the booking
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("existsOverlapping and the status of the booking")
    class StatusOfTheBooking {

        @ParameterizedTest(name = "a {0} booking on the same dates is ignored")
        @DisplayName("with only CONFIRMED, any other status does not count")
        @EnumSource(value = BookingStatus.class, names = "CONFIRMED", mode = EnumSource.Mode.EXCLUDE)
        void onlyConfirmedCounts(BookingStatus status) {
            savedWithStatus(drill, luigi, december(10), december(20), status);
            flushAndClear();

            assertFalse(bookings.existsOverlapping(drill.getId(), december(10), december(20), ONLY_CONFIRMED));
        }

        @Test
        @DisplayName("a pending request next to a confirmed one: only the confirmed dates are busy")
        void pendingDoesNotBlock() {
            savedPending(drill, anna, december(1), december(5));
            savedConfirmed(drill, luigi, december(10), december(20));
            flushAndClear();

            assertFalse(bookings.existsOverlapping(drill.getId(), december(1), december(5), ONLY_CONFIRMED));
            assertTrue(bookings.existsOverlapping(drill.getId(), december(5), december(10), ONLY_CONFIRMED));
        }

        @Test
        @DisplayName("an IN_PROGRESS booking blocks with the statuses of BookingService, not with only CONFIRMED")
        void inProgressBlocksForTheService() {
            savedWithStatus(drill, luigi, december(10), december(20), BookingStatus.IN_PROGRESS);
            flushAndClear();

            assertFalse(bookings.existsOverlapping(drill.getId(), december(15), december(16), ONLY_CONFIRMED));
            assertTrue(bookings.existsOverlapping(drill.getId(), december(15), december(16),
                    BookingService.BLOCKING_STATUSES));
        }

        @Test
        @DisplayName("BLOCKING_STATUSES still sees a CONFIRMED booking, with the same edges")
        void blockingStatusesSeeConfirmed() {
            savedConfirmed(drill, luigi, december(10), december(20));
            flushAndClear();

            assertTrue(bookings.existsOverlapping(drill.getId(), december(20), december(22),
                    BookingService.BLOCKING_STATUSES));
            assertFalse(bookings.existsOverlapping(drill.getId(), december(21), december(22),
                    BookingService.BLOCKING_STATUSES));
        }
    }
}
