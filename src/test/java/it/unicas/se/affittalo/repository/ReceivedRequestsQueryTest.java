package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

@DataJpaTest
@DisplayName("BookingRepository: received requests and pending overlaps (task #173)")
class ReceivedRequestsQueryTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;
    private User laura;
    private User luigi;
    private User anna;
    private Item drill;
    private Item ladder;
    private Item bike;

    private static LocalDate december(int day) {
        return LocalDate.of(2026, 12, day);
    }

    @BeforeEach
    void setUp() {
        City cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        Category diy = entityManager.persist(new Category("Fai da te"));
        mario = savedUser("Mario", "mario@example.com", cassino);
        laura = savedUser("Laura", "laura@example.com", cassino);
        luigi = savedUser("Luigi", "luigi@example.com", cassino);
        anna = savedUser("Anna", "anna@example.com", cassino);
        drill = entityManager.persist(
                new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino));
        ladder = entityManager.persist(
                new Item("Scala", null, new BigDecimal("5.00"), new BigDecimal("20.00"), mario, diy, cassino));
        bike = entityManager.persist(
                new Item("Bicicletta", null, new BigDecimal("12.00"), new BigDecimal("50.00"), laura, diy, cassino));
    }

    @Nested
    @DisplayName("findByItemOwnerIdOrderByRequestedAtDesc (user story #151, criteria 1 and 10)")
    class Received {

        @Test
        @DisplayName("all the requests for the owner's items, of every renter, the most recent first")
        void requestsForTheOwnersItemsNewestFirst() {
            Booking oldest = savedPending(drill, luigi, december(20), december(22));
            Booking middle = savedPending(ladder, anna, december(21), december(23));
            Booking newest = savedPending(drill, anna, december(27), december(28));
            setRequestedAt(oldest, LocalDateTime.of(2026, 12, 1, 9, 0));
            setRequestedAt(middle, LocalDateTime.of(2026, 12, 2, 9, 0));
            setRequestedAt(newest, LocalDateTime.of(2026, 12, 3, 9, 0));
            flushAndClear();

            List<Booking> received = bookings.findByItemOwnerIdOrderByRequestedAtDesc(mario.getId());

            assertEquals(List.of(newest.getId(), middle.getId(), oldest.getId()), ids(received));
        }

        @Test
        @DisplayName("the requests for the items of another owner are not listed")
        void onlyTheOwnersItems() {
            Booking forMario = savedPending(drill, luigi, december(20), december(22));
            savedPending(bike, luigi, december(20), december(22));
            savedPending(bike, mario, december(24), december(25));
            flushAndClear();

            assertEquals(List.of(forMario.getId()), ids(bookings.findByItemOwnerIdOrderByRequestedAtDesc(mario.getId())));
            assertEquals(2, bookings.findByItemOwnerIdOrderByRequestedAtDesc(laura.getId()).size());
        }

        @Test
        @DisplayName("the requests in every status are listed, not only the pending ones")
        void everyStatus() {
            for (BookingStatus status : BookingStatus.values()) {
                savedWithStatus(drill, luigi, december(1), december(2), status);
            }
            flushAndClear();

            assertEquals(BookingStatus.values().length,
                    bookings.findByItemOwnerIdOrderByRequestedAtDesc(mario.getId()).size());
        }

        @Test
        @DisplayName("item, renter, dates, total and status are there for the columns of the table")
        void dataForTheColumns() {
            savedPending(drill, luigi, december(20), december(22));
            flushAndClear();

            Booking request = bookings.findByItemOwnerIdOrderByRequestedAtDesc(mario.getId()).get(0);

            assertEquals("Trapano", request.getItem().getTitle());
            assertEquals("Luigi", request.getRenter().getFirstName());
            assertEquals(december(20), request.getStartDate());
            assertEquals(december(22), request.getEndDate());
            assertEquals(0, new BigDecimal("25.50").compareTo(request.getTotal()));
            assertEquals(BookingStatus.PENDING, request.getStatus());
        }

        @Test
        @DisplayName("an owner who received nothing gets an empty list («Non hai ricevuto richieste»)")
        void nothingReceived() {
            savedPending(bike, luigi, december(20), december(22));
            flushAndClear();

            assertTrue(bookings.findByItemOwnerIdOrderByRequestedAtDesc(mario.getId()).isEmpty());
            assertTrue(bookings.findByItemOwnerIdOrderByRequestedAtDesc(anna.getId()).isEmpty());
        }
    }

    @Nested
    @DisplayName("findPendingOverlapping (user story #151, criterion 6)")
    class PendingOverlapping {

        @Test
        @DisplayName("the other pending requests of the same item that share at least one day")
        void otherPendingThatOverlap() {
            Booking accepted = savedPending(drill, luigi, december(10), december(14));
            Booking inside = savedPending(drill, anna, december(11), december(12));
            Booking lastDay = savedPending(drill, anna, december(14), december(16));
            Booking firstDay = savedPending(drill, anna, december(7), december(10));
            Booking around = savedPending(drill, anna, december(5), december(20));
            flushAndClear();

            List<Booking> found = bookings.findPendingOverlapping(
                    drill.getId(), december(10), december(14), accepted.getId());

            assertEquals(Set.of(inside.getId(), lastDay.getId(), firstDay.getId(), around.getId()), Set.copyOf(ids(found)));
            assertEquals(4, found.size());
        }

        @ParameterizedTest(name = "{0} → {1} does not touch 10 → 14")
        @CsvSource({"5, 9", "15, 18"})
        @DisplayName("a pending request that only comes before or after is left alone")
        void noSharedDay(int start, int end) {
            Booking accepted = savedPending(drill, luigi, december(10), december(14));
            savedPending(drill, anna, december(start), december(end));
            flushAndClear();

            assertTrue(bookings.findPendingOverlapping(
                    drill.getId(), december(10), december(14), accepted.getId()).isEmpty());
        }

        @Test
        @DisplayName("the request being accepted is never in the result")
        void excludesTheGivenBooking() {
            Booking accepted = savedPending(drill, luigi, december(10), december(14));
            flushAndClear();

            assertTrue(bookings.findPendingOverlapping(
                    drill.getId(), december(10), december(14), accepted.getId()).isEmpty());
        }

        @Test
        @DisplayName("the pending requests of another item are left alone")
        void otherItem() {
            Booking accepted = savedPending(drill, luigi, december(10), december(14));
            savedPending(ladder, anna, december(10), december(14));
            flushAndClear();

            assertTrue(bookings.findPendingOverlapping(
                    drill.getId(), december(10), december(14), accepted.getId()).isEmpty());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(value = BookingStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("only PENDING requests: the other statuses are never returned")
        void onlyPending(BookingStatus status) {
            Booking accepted = savedPending(drill, luigi, december(10), december(14));
            savedWithStatus(drill, anna, december(11), december(12), status);
            flushAndClear();

            assertTrue(bookings.findPendingOverlapping(
                    drill.getId(), december(10), december(14), accepted.getId()).isEmpty());
        }
    }

    @Nested
    @DisplayName("existsOverlapping with the blocking statuses (user story #151, criterion 4)")
    class AlreadyBooked {

        @Test
        @DisplayName("a confirmed booking that shares one day blocks the acceptance; the pending one being accepted does not")
        void confirmedSharingOneDay() {
            savedPending(drill, luigi, december(10), december(14));
            Booking confirmed = savedPending(drill, anna, december(14), december(18));
            confirmed.confirm();
            flushAndClear();

            assertTrue(bookings.existsOverlapping(
                    drill.getId(), december(10), december(14), BookingService.BLOCKING_STATUSES));
            assertFalse(bookings.existsOverlapping(
                    drill.getId(), december(5), december(13), BookingService.BLOCKING_STATUSES));
        }
    }

    private User savedUser(String firstName, String email, City city) {
        return entityManager.persist(new User(firstName, "Rossi", email, HASH, city));
    }

    private Booking savedPending(Item item, User renter, LocalDate start, LocalDate end) {
        return bookings.save(new Booking(item, renter, start, end));
    }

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

    private void setRequestedAt(Booking booking, LocalDateTime when) {
        entityManager.flush();
        entityManager.getEntityManager()
                .createNativeQuery("UPDATE bookings SET requested_at = ?1 WHERE id = ?2")
                .setParameter(1, when)
                .setParameter(2, booking.getId())
                .executeUpdate();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private static List<Long> ids(List<Booking> found) {
        List<Long> ids = new ArrayList<>();
        for (Booking booking : found) {
            ids.add(booking.getId());
        }
        return ids;
    }
}
