package it.unicas.se.affittalo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;

/**
 * Data access for {@link Item}, including the filter by category and city
 * (task #72, user story #8).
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

    /**
     * The ACTIVE items of a category and of a city, both optional
     * (user story #8, criteria 3, 4 and 5). The newest come first.
     *
     * <h2>How the optional filters work</h2>
     * <p>Each filter is written as {@code (:id is null or column = :id)}:
     * <ul>
     *   <li>when the parameter is {@code null} the first half is true, so the
     *       condition lets every row through: that filter is switched off;</li>
     *   <li>when it has a value the first half is false, so only the rows
     *       whose column equals the value remain.</li>
     * </ul>
     * <p>So one query covers the four cases: no filter, category only, city
     * only, both together (joined by AND, so a row must satisfy both).
     * The filtering happens in the database, not in the screen (task #72):
     * only the matching rows travel to the application.
     *
     * <h2>Why ids and not the entities</h2>
     * <p>Comparing ids ({@code i.category.id = :categoryId}) reads the foreign
     * key column of {@code items} directly, without an extra join, and binding
     * a {@code null} Long is unambiguous for Hibernate, while a {@code null}
     * entity parameter has no type to infer.
     *
     * <h2>Why the status is inside the query</h2>
     * <p>Suspended items must never appear in the list, whatever the filters
     * (criterion 1). Writing {@code ACTIVE} in the query means no caller can
     * forget it.
     *
     * @param categoryId id of the category to keep, or {@code null} for all categories
     * @param cityId     id of the city to keep, or {@code null} for all cities
     * @return the matching active items, newest first; empty if none match
     */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    @Query("""
            select i from Item i
            where i.status = it.unicas.se.affittalo.model.ItemStatus.ACTIVE
              and (:categoryId is null or i.category.id = :categoryId)
              and (:cityId is null or i.city.id = :cityId)
            order by i.publishedAt desc
            """)
    List<Item> findActiveByCategoryAndCity(@Param("categoryId") Long categoryId,
                                           @Param("cityId") Long cityId);
}
