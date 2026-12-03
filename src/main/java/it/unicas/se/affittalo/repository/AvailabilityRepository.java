package it.unicas.se.affittalo.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.Availability;

/**
 * Data access for {@link Availability} (table {@code availabilities}).
 *
 * <p>For now it only has the methods that {@link JpaRepository} gives for free
 * (save, saveAll, findAll, count, delete…): they are enough for the demo data
 * (task #101). The query that finds overlapping periods belongs to the task
 * «AvailabilityRepository con la ricerca delle sovrapposizioni» (user story #4)
 * and will be added here.
 */
public interface AvailabilityRepository extends JpaRepository<Availability, Long> {
}
