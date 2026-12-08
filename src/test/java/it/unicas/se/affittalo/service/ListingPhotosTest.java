package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

@DisplayName("ListingService.photosOf: the photos of a listing for the gallery (task #139)")
class ListingPhotosTest {

    private ItemPhotoRepository photos;
    private ListingService service;
    private Item drill;

    @BeforeEach
    void setUp() {
        photos = mock(ItemPhotoRepository.class);
        service = new ListingService(mock(ItemRepository.class), photos, mock(CategoryRepository.class),
                mock(CityRepository.class), mock(AuthService.class), mock(PlatformTransactionManager.class));
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        drill = new Item("Trapano", null, new BigDecimal("8.50"), BigDecimal.ZERO, mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);
    }

    @Test
    @DisplayName("the photos come in the order of their position, the cover first")
    void inOrder() {
        byte[] cover = {1};
        byte[] second = {2};
        byte[] third = {3};
        when(photos.findByItemIdOrderByPositionAsc(10L)).thenReturn(List.of(
                new ItemPhoto(drill, 0, "image/png", cover, cover),
                new ItemPhoto(drill, 1, "image/png", second, second),
                new ItemPhoto(drill, 2, "image/jpeg", third, third)));

        List<byte[]> found = service.photosOf(drill);

        assertEquals(3, found.size());
        assertArrayEquals(cover, found.get(0));
        assertArrayEquals(second, found.get(1));
        assertArrayEquals(third, found.get(2));
    }

    @Test
    @DisplayName("a listing without photos gives an empty list")
    void noPhotos() {
        when(photos.findByItemIdOrderByPositionAsc(10L)).thenReturn(List.of());

        assertTrue(service.photosOf(drill).isEmpty());
        assertTrue(service.photosOf(null).isEmpty());
    }

    @Test
    @DisplayName("database down: the service is reported as unavailable")
    void databaseDown() {
        when(photos.findByItemIdOrderByPositionAsc(10L)).thenThrow(new DataAccessResourceFailureException("down"));

        assertThrows(DatabaseUnavailableException.class, () -> service.photosOf(drill));
    }
}
