package it.unicas.se.affittalo.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.BookingStatus;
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

    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    List<Item> findByOwnerIdAndStatusOrderByPublishedAtDesc(Long ownerId, ItemStatus status);

    /**
     * The items of one owner whose status is NOT the one given, newest first
     * (task #170, user story #156, criterion 4).
     *
     * <p>Spring Data builds the query from the name of the method, word by word:
     * {@code OwnerId} becomes {@code owner_id = ?}, {@code StatusNot} becomes
     * {@code status <> ?} and {@code OrderByPublishedAtDesc} sorts from the most
     * recent. «I miei annunci» calls it with {@link ItemStatus#DELETED}, so the
     * owner sees the active and the suspended items, but not the deleted ones.
     *
     * @param ownerId id of the owner
     * @param status  the status to leave out, normally {@link ItemStatus#DELETED}
     * @return the items of the owner in any other status; empty if there are none
     */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    List<Item> findByOwnerIdAndStatusNotOrderByPublishedAtDesc(Long ownerId, ItemStatus status);

    /**
     * Every item of every owner whose status is NOT the one given, newest
     * first and, on the same date, the highest id first, as the list of
     * listings (task #211, user story #161, criterion 4). «Amministrazione»
     * calls it with {@link ItemStatus#DELETED}.
     */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    List<Item> findByStatusNotOrderByPublishedAtDescIdDesc(ItemStatus status);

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
            order by i.publishedAt desc, i.id desc
            """)
    List<Item> findActiveByCategoryAndCity(@Param("categoryId") Long categoryId,
                                           @Param("cityId") Long cityId);

    /**
     * The search of user story #9 (task #109): the ACTIVE items that match a
     * keyword, a rental period, a maximum price, a category and a city.
     * Every filter is optional: {@code null} means "no filter", exactly as in
     * {@link #findActiveByCategoryAndCity}. The newest come first.
     *
     * <h2>The five filters</h2>
     * <ul>
     *   <li><b>keyword</b>: {@code lower(title) like %keyword%} or the same on
     *       the description, so «trapano» finds «Trapano Bosch» and an item that
     *       mentions a drill only in its description. The caller passes it
     *       already trimmed and in lower case (an empty keyword finds every
     *       item, but it is better to pass {@code null}). The characters
     *       {@code %} and {@code _} keep their LIKE meaning;</li>
     *   <li><b>dates</b> ({@code startDate}, {@code endDate}, both included):
     *       the item is kept only if
     *       <ol>
     *         <li>one {@code Availability} of the item covers the whole period
     *             ({@code a.startDate <= startDate and a.endDate >= endDate}), and</li>
     *         <li>no booking of the item in one of {@code blockingStatuses}
     *             shares at least one day with it (same overlap test as
     *             {@link BookingRepository#existsOverlapping}).</li>
     *       </ol>
     *       The date filter is switched on only when <b>both</b> dates are given;
     *       checking that they are both there and in the right order is the
     *       job of the service;</li>
     *   <li><b>maxPrice</b>: {@code pricePerDay <= maxPrice} (the limit itself is included);</li>
     *   <li><b>category</b> and <b>city</b>: by id, as in {@link #findActiveByCategoryAndCity}.</li>
     * </ul>
     *
     * <h2>Why {@code exists} and not a join</h2>
     * <p>A join with availabilities or bookings would repeat an item once per
     * matching row. {@code exists}/{@code not exists} only answer yes or no for
     * each item, so every item comes back at most once and all the work stays
     * in a single query to the database.
     *
     * @param keyword          text to look for, lower case, or {@code null}
     * @param startDate        first day of the rental, or {@code null}
     * @param endDate          last day of the rental (included), or {@code null}
     * @param maxPrice         highest price per day accepted, or {@code null}
     * @param categoryId       id of the category, or {@code null}
     * @param cityId           id of the city, or {@code null}
     * @param blockingStatuses the booking states that make the item busy, normally
     *                         {@code BookingService.BLOCKING_STATUSES}
     *                         (CONFIRMED and IN_PROGRESS); must not be empty
     * @return the matching active items, newest first; empty if none match
     */
    @EntityGraph(attributePaths = {"owner", "owner.city", "category", "city"})
    @Query("""
            select i from Item i
            where i.status = it.unicas.se.affittalo.model.ItemStatus.ACTIVE
              and (:keyword is null
                   or lower(i.title) like concat('%', :keyword, '%')
                   or lower(i.description) like concat('%', :keyword, '%'))
              and (:maxPrice is null or i.pricePerDay <= :maxPrice)
              and (:categoryId is null or i.category.id = :categoryId)
              and (:cityId is null or i.city.id = :cityId)
              and (:startDate is null or :endDate is null
                   or (exists (select a.id from Availability a
                               where a.item = i
                                 and a.startDate <= :startDate
                                 and a.endDate >= :endDate)
                       and not exists (select b.id from Booking b
                                       where b.item = i
                                         and b.status in :blockingStatuses
                                         and b.startDate <= :endDate
                                         and b.endDate >= :startDate)))
            order by i.publishedAt desc, i.id desc
            """)
    List<Item> searchActive(@Param("keyword") String keyword,
                            @Param("startDate") LocalDate startDate,
                            @Param("endDate") LocalDate endDate,
                            @Param("maxPrice") BigDecimal maxPrice,
                            @Param("categoryId") Long categoryId,
                            @Param("cityId") Long cityId,
                            @Param("blockingStatuses") Collection<BookingStatus> blockingStatuses);
}
