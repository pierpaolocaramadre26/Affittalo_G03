package it.unicas.se.affittalo.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.Availability;

public interface AvailabilityRepository extends JpaRepository<Availability, Long> {

    List<Availability> findByItemIdOrderByStartDateAsc(Long itemId);

    List<Availability> findByItemIdInOrderByStartDateAsc(Collection<Long> itemIds);

    @Query("""
            select case when count(a) > 0 then true else false end
            from Availability a
            where a.item.id = :itemId
              and a.startDate <= :endDate
              and a.endDate >= :startDate
            """)
    boolean existsOverlapping(@Param("itemId") Long itemId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate);
}
