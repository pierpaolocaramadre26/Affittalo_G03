package it.unicas.se.affittalo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.Category;

/** Data access for {@link Category}; queries generated from the method names. */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** "... order by name asc", for the ComboBoxes. */
    List<Category> findAllByOrderByNameAsc();

    /** "... where lower(name) = lower(?)", used by the demo data loader. */
    Optional<Category> findByNameIgnoreCase(String name);
}
