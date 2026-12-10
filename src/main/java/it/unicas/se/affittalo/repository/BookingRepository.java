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

    @EntityGraph(attributePaths = {"item", "item.city", "item.owner"})
    List<Booking> findByRenterIdOrderByRequestedAtDesc(Long renterId);

    List<Booking> findByItemIdAndStatusInOrderByStartDateAsc(Long itemId, Collection<BookingStatus> statuses);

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
