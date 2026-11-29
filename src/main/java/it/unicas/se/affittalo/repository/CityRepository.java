package it.unicas.se.affittalo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.City;

/**
 * Data access for {@link City}. As in Lab 04, the queries come from the
 * method names; no SQL is written by hand.
 */
public interface CityRepository extends JpaRepository<City, Long> {

    /** All cities in alphabetical order, for the ComboBoxes: "... order by name asc". */
    List<City> findAllByOrderByNameAsc();

    /** One municipality, e.g. ("Cassino", "FR"): used by the demo data loader (#92). */
    Optional<City> findByNameAndProvince(String name, String province);
}
