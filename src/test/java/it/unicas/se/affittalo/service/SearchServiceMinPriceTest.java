package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.InvalidSearchException.Field;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * The «Prezzo minimo» filter of the list screen, alone and together with
 * «Prezzo massimo». The repositories are Mockito stubs: three listings at
 * 8,50 €, 15,00 € and 20,00 € a day.
 */
@DisplayName("SearchService: minimum price")
class SearchServiceMinPriceTest {

    private ItemRepository items;
    private SearchService service;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        service = new SearchService(items, mock(ItemPhotoRepository.class),
                mock(AvailabilityRepository.class), mock(BookingRepository.class));

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        Category diy = new Category("Fai da te");
        Item drill = item(1L, "Trapano", "8.50", mario, diy, cassino);
        Item tent = item(2L, "Tenda", "15.00", mario, diy, cassino);
        Item bike = item(3L, "Bicicletta", "20.00", mario, diy, cassino);
        when(items.findActiveByCategoryAndCity(null, null)).thenReturn(List.of(drill, tent, bike));
    }

    @ParameterizedTest(name = "minimo {0} -> {1} annunci")
    @CsvSource(delimiter = '|', textBlock = """
            0     | 3
            8.50  | 3
            8.51  | 2
            15    | 2
            20    | 1
            20.01 | 0
            """)
    @DisplayName("keeps the listings with a price per day not below the minimum (bound included)")
    void fromMin(String min, int expected) throws InvalidSearchException {
        assertEquals(expected, service.search(prices(min, null)).size());
    }

    @ParameterizedTest(name = "{0} - {1} -> {2} annunci")
    @CsvSource(delimiter = '|', textBlock = """
            10 | 18 | 1
            8.50 | 20 | 3
            15 | 15 | 1
            """)
    @DisplayName("minimum and maximum together keep the listings between the two")
    void between(String min, String max, int expected) throws InvalidSearchException {
        assertEquals(expected, service.search(prices(min, max)).size());
    }

    @Test
    @DisplayName("a negative minimum is refused on the «Prezzo minimo» field")
    void negative() {
        assertRefused(prices("-1", null), "Il prezzo minimo non può essere negativo");
    }

    @Test
    @DisplayName("a minimum above the maximum is refused on the «Prezzo minimo» field")
    void minAboveMax() {
        assertRefused(prices("30", "20"), "Il prezzo minimo non può superare il prezzo massimo");
    }

    @Test
    @DisplayName("the six-filter constructor still works and means no minimum")
    void oldConstructor() throws InvalidSearchException {
        SearchFilters old = new SearchFilters(null, null, null, new BigDecimal("16"), null, null);
        assertEquals(null, old.minPrice());
        assertEquals(2, service.search(old).size());
    }

    private void assertRefused(SearchFilters filters, String message) {
        InvalidSearchException error = assertThrows(InvalidSearchException.class, () -> service.search(filters));
        assertEquals(Field.MIN_PRICE, error.getField());
        assertEquals(message, error.getMessage());
        // A wrong filter is refused before asking the database.
        verify(items, never()).findActiveByCategoryAndCity(any(), any());
    }

    private static SearchFilters prices(String min, String max) {
        return new SearchFilters(null, null, null, amount(min), amount(max), null, null);
    }

    private static Item item(Long id, String title, String price, User owner, Category category, City city) {
        Item item = new Item(title, null, new BigDecimal(price), BigDecimal.ZERO, owner, category, city);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
