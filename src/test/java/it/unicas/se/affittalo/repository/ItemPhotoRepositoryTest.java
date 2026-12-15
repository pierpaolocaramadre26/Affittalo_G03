package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import jakarta.persistence.PersistenceException;

/**
 * ItemPhoto and ItemPhotoRepository on an in-memory H2 database
 * (Taiga task #135): 1 to 5 photos per listing, position 0 is the cover.
 * Done when a photo linked to an item is saved and read back byte by byte:
 * see {@link #savesAndReadsBackByteByByte()}.
 */
@DataJpaTest
@DisplayName("ItemPhotoRepository on H2")
class ItemPhotoRepositoryTest {

    @Autowired
    private ItemPhotoRepository photos;

    @Autowired
    private ItemRepository items;

    @Autowired
    private TestEntityManager entityManager;

    private User mario;
    private Category diy;
    private City cassino;

    @BeforeEach
    void setUp() {
        cassino = entityManager.persist(
                new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = entityManager.persist(new Category("Fai da te"));
        mario = entityManager.persist(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
    }

    private Item savedItem(String title) {
        return items.save(new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino));
    }

    /** Random bytes: if even one changed on the way, the comparison would fail. */
    private static byte[] randomBytes(int size, long seed) {
        byte[] bytes = new byte[size];
        new Random(seed).nextBytes(bytes);
        return bytes;
    }

    /** Writes the pending INSERTs and empties Hibernate's memory: the next read really hits the database. */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    /** A tiny photo in the given position: enough for the tests on positions and constraints. */
    private static ItemPhoto photo(Item item, int position) {
        return new ItemPhoto(item, position, ItemPhoto.JPEG, new byte[] {(byte) position}, new byte[] {(byte) position});
    }

    @Test
    @DisplayName("saves a photo linked to an item and reads it back byte by byte")
    void savesAndReadsBackByteByByte() {
        Item drill = savedItem("Trapano");
        byte[] original = randomBytes(300_000, 1);
        byte[] thumbnail = randomBytes(4_000, 2);
        photos.save(new ItemPhoto(drill, 0, ItemPhoto.JPEG, original, thumbnail));
        flushAndClear();

        List<ItemPhoto> read = photos.findByItemIdOrderByPositionAsc(drill.getId());

        assertEquals(1, read.size());
        assertEquals(drill.getId(), read.get(0).getItem().getId());
        assertEquals(ItemPhoto.JPEG, read.get(0).getContentType());
        assertArrayEquals(original, read.get(0).getData());
        assertArrayEquals(thumbnail, read.get(0).getThumbnail());
    }

    @Test
    @DisplayName("five photos of one item come back in the order chosen by the owner")
    void fivePhotosInOrder() {
        Item drill = savedItem("Trapano");
        // Saved in shuffled order: the query must sort them by position.
        for (int position : new int[] {3, 0, 4, 1, 2}) {
            photos.save(photo(drill, position));
        }
        flushAndClear();

        List<ItemPhoto> read = photos.findByItemIdOrderByPositionAsc(drill.getId());

        assertEquals(5, read.size());
        for (int position = 0; position < 5; position++) {
            assertEquals(position, read.get(position).getPosition());
        }
        assertTrue(read.get(0).isCover());
        assertEquals(5, photos.countByItemId(drill.getId()));
    }

    @Test
    @DisplayName("a photo of exactly 5 MB fits in the column")
    void fiveMegabytesFit() {
        Item tent = savedItem("Tenda");
        byte[] original = randomBytes(ItemPhoto.MAX_SIZE_BYTES, 3);
        photos.save(new ItemPhoto(tent, 0, ItemPhoto.PNG, original, randomBytes(100, 4)));
        flushAndClear();

        assertArrayEquals(original, photos.findByItemIdOrderByPositionAsc(tent.getId()).get(0).getData());
    }

    @Test
    @DisplayName("the list gets only the cover thumbnail of each requested item, in one query")
    void coverThumbnailsOfAList() {
        Item drill = savedItem("Trapano");
        Item tent = savedItem("Tenda");
        Item kayak = savedItem("Kayak");        // has a photo, but is not in the list
        photos.save(new ItemPhoto(drill, 0, ItemPhoto.JPEG, randomBytes(1_000, 5), new byte[] {1, 0}));
        photos.save(new ItemPhoto(drill, 1, ItemPhoto.JPEG, randomBytes(1_000, 6), new byte[] {1, 1}));
        photos.save(new ItemPhoto(tent, 0, ItemPhoto.PNG, randomBytes(1_000, 7), new byte[] {2, 0}));
        photos.save(new ItemPhoto(kayak, 0, ItemPhoto.PNG, randomBytes(1_000, 8), new byte[] {4, 0}));
        flushAndClear();

        List<ItemThumbnail> thumbnails = photos.findCoverThumbnailsByItemIds(List.of(drill.getId(), tent.getId()));

        // The order is not guaranteed: match by item id, as the list screen will do.
        Map<Long, byte[]> byItem = new HashMap<>();
        for (ItemThumbnail thumbnail : thumbnails) {
            byItem.put(thumbnail.itemId(), thumbnail.thumbnail());
        }
        assertEquals(2, thumbnails.size(), "one thumbnail per item, even if the drill has two photos");
        assertArrayEquals(new byte[] {1, 0}, byItem.get(drill.getId()), "the cover, not the second photo");
        assertArrayEquals(new byte[] {2, 0}, byItem.get(tent.getId()));
        assertFalse(byItem.containsKey(kayak.getId()), "not requested");
    }

    @Test
    @DisplayName("an empty list of ids gives no thumbnails and no error")
    void thumbnailsOfAnEmptyList() {
        assertTrue(photos.findCoverThumbnailsByItemIds(List.of()).isEmpty());
    }

    @Test
    @DisplayName("UNIQUE: two photos in the same position of the same item are refused by the database")
    void onePhotoPerPosition() {
        Item drill = savedItem("Trapano");
        photos.save(photo(drill, 0));
        entityManager.flush();

        // With IDENTITY ids the INSERT runs at once, inside save(): the repository
        // turns the database error into Spring's DataIntegrityViolationException.
        assertThrows(DataIntegrityViolationException.class, () -> {
            photos.save(photo(drill, 0));
            entityManager.flush();
        });
    }

    @Test
    @DisplayName("the same position is fine for two different items")
    void samePositionDifferentItems() {
        photos.save(photo(savedItem("Trapano"), 0));
        photos.save(photo(savedItem("Tenda"), 0));
        entityManager.flush();

        assertEquals(2, photos.count());
    }

    @Test
    @DisplayName("CHECK + UNIQUE: the database refuses a sixth photo (position 5)")
    void noSixthPhoto() {
        Item drill = savedItem("Trapano");
        for (int position = 0; position < ItemPhoto.MAX_PHOTOS_PER_ITEM; position++) {
            photos.save(photo(drill, position));
        }
        entityManager.flush();

        // Native SQL skips the constructor: only the CHECK on position can stop this row.
        // Positions 0-4 are all taken (UNIQUE), so a sixth photo has nowhere to go.
        assertThrows(PersistenceException.class, () -> insertNative(drill.getId(), 5, "image/jpeg"));
        assertEquals(5, photos.countByItemId(drill.getId()));
    }

    @Test
    @DisplayName("CHECK: a content type other than JPG or PNG is refused by the database")
    void contentTypeCheck() {
        Item drill = savedItem("Trapano");
        entityManager.flush();

        assertThrows(PersistenceException.class, () -> insertNative(drill.getId(), 0, "image/gif"));
    }

    @Test
    @DisplayName("ON DELETE CASCADE: deleting an item row deletes all its photos")
    void photosGoWithTheirItem() {
        Item drill = savedItem("Trapano");
        photos.save(photo(drill, 0));
        photos.save(photo(drill, 1));
        flushAndClear();

        entityManager.getEntityManager()
                .createNativeQuery("DELETE FROM items WHERE id = ?1")
                .setParameter(1, drill.getId())
                .executeUpdate();

        assertEquals(0, photos.count());
    }

    /** INSERT written by hand, to test the database constraints without the checks of the constructor. */
    private void insertNative(Long itemId, int position, String contentType) {
        entityManager.getEntityManager()
                .createNativeQuery("INSERT INTO item_photos (item_id, position, content_type, data, thumbnail) "
                        + "VALUES (?1, ?2, ?3, ?4, ?5)")
                .setParameter(1, itemId)
                .setParameter(2, position)
                .setParameter(3, contentType)
                .setParameter(4, new byte[] {1})
                .setParameter(5, new byte[] {1})
                .executeUpdate();
    }
}
