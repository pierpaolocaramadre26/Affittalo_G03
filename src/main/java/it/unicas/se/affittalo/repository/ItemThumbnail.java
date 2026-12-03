package it.unicas.se.affittalo.repository;

/**
 * The cover thumbnail of one listing, without the original photo: what the
 * list of listings needs for each row (user story "Foto dell'annuncio",
 * criterion 8).
 *
 * <p>It is not an entity: {@link ItemPhotoRepository#findCoverThumbnailsByItemIds}
 * builds it directly in the query ({@code select new ...}), so the 5 MB
 * column {@code data} is never read.
 *
 * @param itemId    id of the item the thumbnail belongs to
 * @param thumbnail bytes of the 120 px image of the cover photo (JPG or PNG)
 */
public record ItemThumbnail(Long itemId, byte[] thumbnail) {
}
