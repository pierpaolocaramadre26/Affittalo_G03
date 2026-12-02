package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * SearchService with a mock repository: it checks only what the service adds
 * on top of the query (null means "no filter", database errors become
 * «Servizio non disponibile»). The query itself is tested on H2 in
 * {@code ItemFilterQueryTest}.
 */
@DisplayName("SearchService")
class SearchServiceTest {

    private ItemRepository items;
    private SearchService service;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        service = new SearchService(items);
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
