package it.unicas.se.affittalo.model;

import org.hibernate.Length;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * One photo of a listing (user story "Foto dell'annuncio", Taiga task #135).
 * A listing has from {@value #MIN_PHOTOS_PER_ITEM} to {@value #MAX_PHOTOS_PER_ITEM}
 * photos: at least one is required.
 *
 * <p>Each row holds two images of the same photo:
 * <ul>
 *   <li>{@code data}: the original file chosen by the owner, at most 5 MB,
 *       shown in the item page (criterion 7);</li>
 *   <li>{@code thumbnail}: a copy already reduced to 120 px by the listing
 *       service, shown in the list next to the title (criterion 8). It weighs
 *       a few KB, so the list never has to shrink 200 big photos on the fly.</li>
 * </ul>
 *
 * <h2>Why a separate table and not two columns in {@code items}</h2>
 * <p>The list of listings reads every active item. If the photo were a column
 * of {@code items}, that query would also carry up to 5 MB per row. With a
 * table of its own, the list query does not even mention the photos; the
 * thumbnails are read apart, with one query for all the rows
 * ({@code ItemPhotoRepository.findCoverThumbnailsByItemIds}).
 *
 * <h2>Why the relationship is written only here</h2>
 * <p>{@link Item} does not have a {@code photos} field: the link goes one way,
 * from each photo to its item ({@code @ManyToOne}: many photos, one item).
 * So loading an {@code Item} never loads, or even looks for, its photos, and
 * the class {@code Item} stays unchanged.
 *
 * <h2>From 1 to 5 photos, in order</h2>
 * <p>Each photo has a {@code position} from 0 to 4: the order in which the
 * owner chose them, and the order of the item page. Position 0 is the
 * <b>cover</b>: its thumbnail is the one shown in the list.
 * <p>The limit of 5 is guaranteed by the database itself, with two constraints
 * together:
 * <ul>
 *   <li>CHECK {@code position between 0 and 4}: only five possible positions;</li>
 *   <li>UNIQUE {@code (item_id, position)}: each position used at most once per item.</li>
 * </ul>
 * <p>Five positions, each used once: a sixth photo has nowhere to go.
 *
 * <h2>Who guarantees "at least one"</h2>
 * <p>The minimum cannot be written as a constraint of this table: a CHECK
 * looks at one row at a time, and an item without photos has no rows here to
 * look at. It is guaranteed by the listing service, which refuses to publish
 * without a photo and saves the item and its photos in the same transaction:
 * either the item is saved with all its photos, or nothing is saved.
 *
 * <h2>Checks, as in {@link Item}</h2>
 * <p>The listing service checks the file and turns every problem into the
 * exact message of the criteria ("Formato non supportato, usa JPG o PNG",
 * "La foto supera i 5 MB", "Impossibile leggere la foto"). The constructor
 * repeats the rules with an {@link IllegalArgumentException}, so a wrong
 * photo cannot even be created; the CHECK constraint on {@code content_type}
 * is the last line of defence in the database.
 */
@Entity
@Table(name = "item_photos",
       uniqueConstraints = @UniqueConstraint(name = "uk_item_photos_item_position",
                                             columnNames = {"item_id", "position"}))
@Check(name = "ck_item_photos_content_type",
       constraints = "content_type in ('" + ItemPhoto.JPEG + "', '" + ItemPhoto.PNG + "')")
@Check(name = "ck_item_photos_position",
       constraints = "position between 0 and " + (ItemPhoto.MAX_PHOTOS_PER_ITEM - 1))
public class ItemPhoto {

    /** Content type of a JPG photo (the files *.jpg and *.jpeg). */
    public static final String JPEG = "image/jpeg";

    /** Content type of a PNG photo. */
    public static final String PNG = "image/png";

    /**
     * The largest photo accepted: 5 MB, read as 5 x 1024 x 1024 bytes
     * (criterion 3). Public so the listing service uses this same number.
     *
     * <p>MySQL 8.4 accepts packets up to 64 MB by default
     * ({@code max_allowed_packet}), so a 5 MB INSERT needs no configuration.
     */
    public static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    /** The fewest photos a listing can have: the photo is required. */
    public static final int MIN_PHOTOS_PER_ITEM = 1;

    /** The most photos a listing can have. Public so the service and the GUI use this same number. */
    public static final int MAX_PHOTOS_PER_ITEM = 5;

    /** Position of the cover photo, the one whose thumbnail appears in the list. */
    public static final int COVER_POSITION = 0;

    /**
     * Width in pixels of the thumbnail shown in the list.
     *
     * <p>It was 120 px when the thumbnail was a small column of a table. The
     * card of the list draws the cover 220 x 150 points, and on a Retina
     * screen a point is 2 pixels: a 120 px image was enlarged almost four
     * times and looked blurred. 480 px covers the card on a Retina screen and
     * is still a few tens of KB, against the megabytes of the original.
     * The thumbnail is made when the listing is published: photos published
     * before this change keep their 120 px thumbnail.
     */
    public static final int THUMBNAIL_WIDTH = 480;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * The item this photo belongs to.
     * - @ManyToOne: an item can have several photos (up to 5, see the
     *   constraints in @Table and @Check above).
     * - LAZY: reading a photo does not also read item, owner, category and
     *   city; whoever looks for a photo already has the item in hand.
     * - @OnDelete(CASCADE): the foreign key is created with ON DELETE CASCADE,
     *   so if an item row is ever deleted its photo goes with it, instead of
     *   blocking the delete or staying behind without an item.
     */
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", nullable = false,
                foreignKey = @ForeignKey(name = "fk_item_photos_item"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Item item;

    /*
     * 0 to 4: the order of the photos; 0 is the cover. "position" is not a
     * reserved word in MySQL or H2, so it can be used as a column name.
     */
    @Column(name = "position", nullable = false)
    private int position;

    /** "image/jpeg" or "image/png": the GUI and the CHECK constraint need nothing else. */
    @Column(name = "content_type", length = 10, nullable = false)
    private String contentType;

    /*
     * The original photo, a large binary column.
     * - @Lob says "large object": BLOB on H2.
     * - length = Length.LONG32 is needed for MySQL: Hibernate picks the MySQL
     *   type from the length, and with the default length (255) it would
     *   create a TINYBLOB, which holds only 255 bytes. With LONG32 it creates
     *   a LONGBLOB (up to 4 GB), so 5 MB fit with room to spare. Reading an ItemPhoto entity reads the whole row, original
     * included: that is why the list uses the thumbnail-only query of
     * ItemPhotoRepository instead of loading the entities.
     */
    @Lob
    @Column(name = "data", nullable = false, length = Length.LONG32)
    private byte[] data;

    /*
     * The copy reduced to THUMBNAIL_WIDTH (480) px wide, same format as data.
     * It weighs a few KB, but a PNG may still pass the 64 KB of a plain BLOB:
     * same LONGBLOB as the original, so no size can surprise us.
     */
    @Lob
    @Column(name = "thumbnail", nullable = false, length = Length.LONG32)
    private byte[] thumbnail;

    /** Required by JPA. */
    protected ItemPhoto() {
    }

    /**
     * Creates the photo of an item. The listing service has already checked
     * the file and built the thumbnail; this constructor only refuses the
     * values that must never reach the database.
     *
     * @param item        the listing the photo belongs to, not null
     * @param position    0 to 4, the order chosen by the owner; 0 is the cover
     * @param contentType {@link #JPEG} or {@link #PNG}
     * @param data        the bytes of the original file, 1 byte to {@link #MAX_SIZE_BYTES}
     * @param thumbnail   the bytes of the reduced copy, not empty
     * @throws IllegalArgumentException if a rule is violated
     */
    public ItemPhoto(Item item, int position, String contentType, byte[] data, byte[] thumbnail) {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (!isValidPosition(position)) {
            throw new IllegalArgumentException("position must be between 0 and " + (MAX_PHOTOS_PER_ITEM - 1));
        }
        if (!isSupportedContentType(contentType)) {
            throw new IllegalArgumentException("content type must be " + JPEG + " or " + PNG);
        }
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("photo must not be empty");
        }
        if (!isWithinMaxSize(data.length)) {
            throw new IllegalArgumentException("photo must not exceed " + MAX_SIZE_BYTES + " bytes");
        }
        if (thumbnail == null || thumbnail.length == 0) {
            throw new IllegalArgumentException("thumbnail must not be empty");
        }
        this.item = item;
        this.position = position;
        this.contentType = contentType;
        this.data = data;
        this.thumbnail = thumbnail;
    }

    /** Rule: only JPG and PNG are accepted (criterion 2). Used also by the listing service. */
    public static boolean isSupportedContentType(String contentType) {
        return JPEG.equals(contentType) || PNG.equals(contentType);
    }

    /** Rule: positions go from 0 to 4, so at most 5 photos per listing. */
    public static boolean isValidPosition(int position) {
        return position >= 0 && position < MAX_PHOTOS_PER_ITEM;
    }

    /** Rule: a listing has from 1 to 5 photos. Used by the listing service and the GUI. */
    public static boolean isValidNumberOfPhotos(int numberOfPhotos) {
        return numberOfPhotos >= MIN_PHOTOS_PER_ITEM && numberOfPhotos <= MAX_PHOTOS_PER_ITEM;
    }

    /** Rule: at most 5 MB (criterion 3). Used also by the listing service. */
    public static boolean isWithinMaxSize(long sizeInBytes) {
        return sizeInBytes <= MAX_SIZE_BYTES;
    }

    public Long getId() {
        return id;
    }

    /** The item; outside a transaction it is available only if it was loaded with the photo. */
    public Item getItem() {
        return item;
    }

    /** 0 to 4; 0 is the cover. */
    public int getPosition() {
        return position;
    }

    /** True for the photo shown in the list. */
    public boolean isCover() {
        return position == COVER_POSITION;
    }

    public String getContentType() {
        return contentType;
    }

    /**
     * The original photo. The array is returned as it is, without a copy, to
     * avoid duplicating up to 5 MB at every call: do not modify it.
     */
    public byte[] getData() {
        return data;
    }

    /** The 120 px thumbnail. Do not modify the returned array. */
    public byte[] getThumbnail() {
        return thumbnail;
    }

    /** Same id, same photo. See {@link City#equals(Object)}. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof ItemPhoto photo && id != null && id.equals(photo.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return ItemPhoto.class.hashCode();
    }

    /** No bytes in the text: printing 5 MB in a log would be useless. */
    @Override
    public String toString() {
        int size = 0;
        if (data != null) {
            size = data.length;
        }
        return "ItemPhoto[" + id + ", #" + position + ", " + contentType + ", " + size + " bytes]";
    }
}
