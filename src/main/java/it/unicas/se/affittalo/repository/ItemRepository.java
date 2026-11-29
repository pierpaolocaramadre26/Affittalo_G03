package it.unicas.se.affittalo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;

/**
 * Data access for {@link Item}. The filter by category and city (task #72)
 * goes here.
 *
 * <h2>Why the {@code @EntityGraph}</h2>
 * <p>Each item has an owner, a category and a city. Without the entity graph,
 * Hibernate would read the 200 items with one query and then fetch the related
 * rows with more queries, one batch per row: the "N+1 selects" problem. The
 * entity graph asks for everything in a single query with JOINs, which is what
 * keeps the list under the two seconds of user story #8.
 */
public interface ItemRepository extends JpaRepository<Item, Long> {

    /** "... where status = ? order by published_at desc": the newest first. */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    List<Item> findByStatusOrderByPublishedAtDesc(ItemStatus status);

    /** The items of one owner, for "I miei annunci": "... where owner_id = ?". */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    List<Item> findByOwnerIdOrderByPublishedAtDesc(Long ownerId);
}
