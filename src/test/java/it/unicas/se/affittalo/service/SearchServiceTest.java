package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.ItemThumbnail;

/**
 * SearchService with a mock repository: it checks only what the service adds
 * on top of the query (null means "no filter", database errors become
 * «Servizio non disponibile»). The query itself is tested on H2 in
 * {@code ItemFilterQueryTest}.
 *
 * <p>Since task #142 the service also gives the covers of the cards. The
 * tests at the end check the part that needs no database (no listing, no
 * query; database down); the single query on real photos is tested on H2 in
 * {@code SearchServiceCoversH2Test}.
 */
@DisplayName("SearchService")
class SearchServiceTest {

    private ItemRepository items;
    private ItemPhotoRepository photos;
    private SearchService service;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        photos = mock(ItemPhotoRepository.class);
        service = new SearchService(items, photos, mock(AvailabilityRepository.class), mock(BookingRepository.class));
    }

    @Test
    @DisplayName("no filter selected: asks the repository for every active item")
    void noFilterPassesNulls() {
        when(items.findActiveByCategoryAndCity(null, null)).thenReturn(List.of());

        assertEquals(List.of(), service.filter(null, null));
        verify(items).findActiveByCategoryAndCity(null, null);
    }

    @Test
    @DisplayName("«Categoria» only: passes the id of the category and null for the city (task #73)")
    void categoryOnlyPassesItsId() {
        service.filter(category(3L), null);

        verify(items).findActiveByCategoryAndCity(3L, null);
    }

    @Test
    @DisplayName("«Città» only: passes null for the category and the id of the city (task #73)")
    void cityOnlyPassesItsId() {
        service.filter(null, city(7L));

        verify(items).findActiveByCategoryAndCity(null, 7L);
    }

    @Test
    @DisplayName("both filters: passes both ids, the category first (task #73)")
    void bothFiltersPassBothIds() {
        service.filter(category(3L), city(7L));

        verify(items).findActiveByCategoryAndCity(3L, 7L);
    }

    @Test
    @DisplayName("database down: «Servizio non disponibile», not an exception of Spring")
    void databaseDown() {
        when(items.findActiveByCategoryAndCity(any(), any()))
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        DatabaseUnavailableException error = assertThrows(DatabaseUnavailableException.class,
                () -> service.filter(null, null));
        assertEquals("Servizio non disponibile, riprova più tardi", error.getMessage());
    }

    // ------------------------------------------------------------------
    // Covers of the cards (task #142)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("covers: no listing shown → empty map and no query at all (task #142)")
    void noListingsNoQuery() {
        assertTrue(service.coverThumbnails(List.of()).isEmpty());
        assertTrue(service.coverThumbnails(null).isEmpty());

        // «Nessun annuncio trovato» must not cost a trip to the database.
        verify(photos, never()).findCoverThumbnailsByItemIds(anyCollection());
    }

    @Test
    @DisplayName("covers: thumbnails are matched to the listings by id; a listing without photo is not in the map")
    void thumbnailsMatchedById() {
        byte[] drillCover = {1, 2, 3};
        when(photos.findCoverThumbnailsByItemIds(List.of(1L, 2L)))
                .thenReturn(List.of(new ItemThumbnail(1L, drillCover)));

        var covers = service.coverThumbnails(List.of(item(1L), item(2L)));

        assertArrayEquals(drillCover, covers.get(1L));
        // Listing 2 has no photo: null, so the card shows the placeholder (criterion 7).
        assertNull(covers.get(2L));
        // A listing without id must not make the screen fail (Map.of() would throw here).
        assertNull(covers.get(null));
    }

    @Test
    @DisplayName("covers: database down → «Servizio non disponibile», as for the search")
    void coversDatabaseDown() {
        when(photos.findCoverThumbnailsByItemIds(anyCollection()))
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        DatabaseUnavailableException error = assertThrows(DatabaseUnavailableException.class,
                () -> service.coverThumbnails(List.of(item(1L))));
        assertEquals("Servizio non disponibile, riprova più tardi", error.getMessage());
    }

    /** A listing as the search returns it: already saved, so with an id. */
    private static Item item(long id) {
        City cassino = city(7L);
        User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        Item item = new Item("Trapano", null, new BigDecimal("8.50"), BigDecimal.ZERO, mario, category(3L), cassino);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    /** A category as the ComboBox gives it: already saved, so with an id. */
    private static Category category(long id) {
        Category category = new Category("Fai da te");
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }

    private static City city(long id) {
        City city = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        ReflectionTestUtils.setField(city, "id", id);
        return city;
    }
}
