package it.unicas.se.affittalo.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;

/**
 * Data access for {@link Booking} (table {@code bookings}).
 *
 * <p>Besides the methods of {@link JpaRepository}, it only counts the bookings
 * in a given status, used by the demo data (task #101) to log how many
 * confirmed bookings were loaded. The query that finds confirmed bookings
 * overlapping some dates belongs to the task «BookingRepository con la ricerca
 * delle prenotazioni confermate sovrapposte» (user story #14) and will be
 * added here.
 */
public interface BookingRepository extends JpaRepository<Booking, Long> {

    /**
     * Number of bookings in that status. Spring Data writes the query from the
     * method name: {@code SELECT COUNT(*) FROM bookings WHERE status = ?}.
     */
    long countByStatus(BookingStatus status);
}
