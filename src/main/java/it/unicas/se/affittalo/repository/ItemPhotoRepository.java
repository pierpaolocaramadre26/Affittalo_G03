package it.unicas.se.affittalo.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.ItemPhoto;

/**
 * Data access for {@link ItemPhoto} (Taiga task #135). A listing has from 1
 * to 5 photos; the one in position 0 is the cover.
 *
 * <p>Who uses what:
 * <ul>
 *   <li>the listing service saves the photos with {@link #saveAll}, in the
 *       same transaction as the item (criterion 9);</li>
 *   <li>the item page reads all the photos of the item, in order, with
 *       {@link #findByItemIdOrderByPositionAsc} (criterion 7);</li>
 *   <li>the list reads the cover thumbnails of all its rows with
 *       {@link #findCoverThumbnailsByItemIds}, one query in total (criterion 8).</li>
 * </ul>
 */
public interface ItemPhotoRepository extends JpaRepository<ItemPhoto, Long> {

    /**
     * All the photos of one item, originals included, in the order chosen by
     * the owner: "... where item_id = ? order by position".
     * Spring Data writes the query from the method name ({@code ItemId} means
     * the id of the related item, read from the column {@code item_id}).
     *
     * @param itemId id of the item
     * @return 1 to 5 photos, the cover first; empty only for an item saved
     *         before photos became required (the page then shows the placeholder)
     */
    List<ItemPhoto> findByItemIdOrderByPositionAsc(Long itemId);

    /**
     * Only the cover thumbnails of the given items, for the list of listings.
     *
     * <h2>Why a query of its own</h2>
     * <ul>
     *   <li>{@code select new ItemThumbnail(...)} reads two columns,
     *       {@code item_id} and {@code thumbnail}: the original photos (up to
     *       5 MB each) never leave the database;</li>
     *   <li>{@code p.position = 0} keeps only the cover: one thumbnail per
     *       item, even when the item has five photos;</li>
     *   <li>{@code in :itemIds} fetches the thumbnails of all the rows with a
     *       single query, instead of one query per row (the "N+1 selects"
     *       problem described in {@link ItemRepository}).</li>
     * </ul>
     * <p>{@code p.item.id} reads the foreign key {@code item_id} directly,
     * without a join with {@code items}.
     *
     * <p>The order of the result is not guaranteed: match the thumbnails to
     * the rows through {@code itemId} (for example with a
     * {@code Map<Long, byte[]>}). An item missing from the result has no
     * photo (only possible for data saved before photos became required):
     * show the placeholder.
     *
     * @param itemIds ids of the items shown in the list; with an empty list
     *                Hibernate writes {@code where 1=0} and the result is empty
     * @return one {@link ItemThumbnail} for each item of the list
     */
    @Query("""
            select new it.unicas.se.affittalo.repository.ItemThumbnail(p.item.id, p.thumbnail)
            from ItemPhoto p
            where p.item.id in :itemIds
              and p.position = it.unicas.se.affittalo.model.ItemPhoto.COVER_POSITION
            """)
    List<ItemThumbnail> findCoverThumbnailsByItemIds(@Param("itemIds") Collection<Long> itemIds);

    /**
     * Deletes all the photos of one item, with a single
     * "delete from item_photos where item_id = ?" (task #177): the edit of a
     * listing replaces the old photos with the new ones.
     *
     * <p>A {@code @Query} and not the derived {@code deleteByItemId}: Spring
     * Data would first load every photo (originals of up to 5 MB included)
     * only to remove them one by one. {@code flushAutomatically} sends any
     * pending change of the item before the DELETE.
     *
     * <p>Must run inside a transaction (the listing service opens one).
     *
     * @return how many photos were deleted
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from ItemPhoto p where p.item.id = :itemId")
    int deleteByItemId(@Param("itemId") Long itemId);

    /** How many photos an item has, without reading any image: "select count(*) ... where item_id = ?". */
    long countByItemId(Long itemId);
}
