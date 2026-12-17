package it.unicas.se.affittalo.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    long countByStatus(BookingStatus status);

    /**
     * The bookings in a status whose end date comes before the given day
     * (task #203). Spring Data writes the query from the name of the method:
     * {@code where status = ? and end_date < ?}. BookingService uses it to
     * find the CONFIRMED rentals ended more than 14 days ago.
     */
    List<Booking> findByStatusAndEndDateBefore(BookingStatus status, LocalDate day);

    @EntityGraph(attributePaths = {"item", "item.city", "item.owner"})
    List<Booking> findByRenterIdOrderByRequestedAtDesc(Long renterId);

    List<Booking> findByItemIdAndStatusInOrderByStartDateAsc(Long itemId, Collection<BookingStatus> statuses);

    /**
     * True if the item has at least one booking in one of the statuses given
     * (task #180): the deletion of a listing is refused while a rental is
     * confirmed and not yet concluded.
     */
    boolean existsByItemIdAndStatusIn(Long itemId, Collection<BookingStatus> statuses);

    /** The bookings of an item in one status, e.g. the PENDING requests to reject when the item is deleted (task #180). */
    List<Booking> findByItemIdAndStatus(Long itemId, BookingStatus status);

    @EntityGraph(attributePaths = {"item", "item.city", "item.owner", "renter"})
    List<Booking> findByItemOwnerIdOrderByRequestedAtDesc(Long ownerId);

    @Query("""
            select b
            from Booking b
            where b.item.id = :itemId
              and b.status = it.unicas.se.affittalo.model.BookingStatus.PENDING
              and b.id <> :excludedId
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            order by b.requestedAt asc
            """)
    List<Booking> findPendingOverlapping(@Param("itemId") Long itemId,
                                         @Param("startDate") LocalDate startDate,
                                         @Param("endDate") LocalDate endDate,
                                         @Param("excludedId") Long excludedId);

    @Query("""
            select case when count(b) > 0 then true else false end
            from Booking b
            where b.item.id = :itemId
              and b.status in :statuses
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            """)
    boolean existsOverlapping(@Param("itemId") Long itemId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate,
                              @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
            select distinct b.item.id
            from Booking b
            where b.item.id in :itemIds
              and b.status in :statuses
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            """)
    List<Long> findItemIdsBookedBetween(@Param("itemIds") Collection<Long> itemIds,
                                        @Param("startDate") LocalDate startDate,
                                        @Param("endDate") LocalDate endDate,
                                        @Param("statuses") Collection<BookingStatus> statuses);
}
