package it.unicas.se.affittalo.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules of {@link ItemPhoto} (Taiga task #135), without Spring and
 * without a database. The user-facing messages are tested on the listing
 * service; here we check that a wrong photo cannot even be created.
 */
@DisplayName("ItemPhoto")
class ItemPhotoTest {

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
    private static final Category DIY = new Category("Fai da te");
    private static final User MARIO = new User("Mario", "Rossi", "mario@example.com",
            "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", CASSINO);
    private static final Item DRILL = new Item("Trapano Bosch", "700 W",
            new BigDecimal("8.50"), new BigDecimal("30.00"), MARIO, DIY, CASSINO);

    /** A few fake bytes: the entity does not decode images, the service does. */
    private static final byte[] PHOTO = {1, 2, 3, 4};
    private static final byte[] THUMBNAIL = {5, 6};

    @Test
    @DisplayName("a valid photo keeps item, content type, original and thumbnail")
    void validPhoto() {
        ItemPhoto photo = new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, PHOTO, THUMBNAIL);

        assertEquals(DRILL, photo.getItem());
        assertEquals(0, photo.getPosition());
        assertTrue(photo.isCover());
        assertEquals("image/jpeg", photo.getContentType());
        assertArrayEquals(PHOTO, photo.getData());
        assertArrayEquals(THUMBNAIL, photo.getThumbnail());
    }

    @Test
    @DisplayName("PNG is accepted as well as JPG")
    void pngIsAccepted() {
        assertEquals("image/png", new ItemPhoto(DRILL, 0, ItemPhoto.PNG, PHOTO, THUMBNAIL).getContentType());
    }

    @Test
    @DisplayName("a photo without an item is refused")
    void refusesNullItem() {
        assertThrows(IllegalArgumentException.class, () -> new ItemPhoto(null, 0, ItemPhoto.JPEG, PHOTO, THUMBNAIL));
    }

    @ParameterizedTest(name = "content type \"{0}\" is refused")
    @NullAndEmptySource
    @ValueSource(strings = { "image/gif", "image/webp", "application/pdf", "IMAGE/JPEG", "image/jpg" })
    void refusesOtherContentTypes(String contentType) {
        assertFalse(ItemPhoto.isSupportedContentType(contentType));
        assertThrows(IllegalArgumentException.class, () -> new ItemPhoto(DRILL, 0, contentType, PHOTO, THUMBNAIL));
    }

    @Test
    @DisplayName("an empty or missing original is refused")
    void refusesEmptyData() {
        assertThrows(IllegalArgumentException.class, () -> new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, null, THUMBNAIL));
        assertThrows(IllegalArgumentException.class,
                () -> new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, new byte[0], THUMBNAIL));
    }

    @Test
    @DisplayName("an empty or missing thumbnail is refused")
    void refusesEmptyThumbnail() {
        assertThrows(IllegalArgumentException.class, () -> new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, PHOTO, null));
        assertThrows(IllegalArgumentException.class, () -> new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, PHOTO, new byte[0]));
    }

    @Test
    @DisplayName("exactly 5 MB is accepted, one byte more is refused")
    void fiveMegabytesIsTheLimit() {
        assertEquals(5_242_880, ItemPhoto.MAX_SIZE_BYTES);
        assertTrue(ItemPhoto.isWithinMaxSize(ItemPhoto.MAX_SIZE_BYTES));
        assertFalse(ItemPhoto.isWithinMaxSize(ItemPhoto.MAX_SIZE_BYTES + 1L));

        new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, new byte[ItemPhoto.MAX_SIZE_BYTES], THUMBNAIL);
        assertThrows(IllegalArgumentException.class,
                () -> new ItemPhoto(DRILL, 0, ItemPhoto.JPEG, new byte[ItemPhoto.MAX_SIZE_BYTES + 1], THUMBNAIL));
    }

    @ParameterizedTest(name = "position {0} is accepted")
    @ValueSource(ints = { 0, 1, 2, 3, 4 })
    void fivePositions(int position) {
        ItemPhoto photo = new ItemPhoto(DRILL, position, ItemPhoto.JPEG, PHOTO, THUMBNAIL);

        assertEquals(position, photo.getPosition());
        assertEquals(position == 0, photo.isCover(), "only position 0 is the cover");
    }

    @ParameterizedTest(name = "position {0} is refused")
    @ValueSource(ints = { -1, 5, 6 })
    void refusesPositionsOutsideZeroToFour(int position) {
        assertFalse(ItemPhoto.isValidPosition(position));
        assertThrows(IllegalArgumentException.class,
                () -> new ItemPhoto(DRILL, position, ItemPhoto.JPEG, PHOTO, THUMBNAIL));
    }

    @Test
    @DisplayName("a listing needs from 1 to 5 photos")
    void oneToFivePhotos() {
        assertFalse(ItemPhoto.isValidNumberOfPhotos(0), "the photo is required");
        for (int n = 1; n <= 5; n++) {
            assertTrue(ItemPhoto.isValidNumberOfPhotos(n));
        }
        assertFalse(ItemPhoto.isValidNumberOfPhotos(6));
    }

    @Test
    @DisplayName("toString shows the size, not the bytes")
    void toStringHasNoBytes() {
        assertEquals("ItemPhoto[null, #0, image/png, 4 bytes]",
                new ItemPhoto(DRILL, 0, ItemPhoto.PNG, PHOTO, THUMBNAIL).toString());
    }
}
