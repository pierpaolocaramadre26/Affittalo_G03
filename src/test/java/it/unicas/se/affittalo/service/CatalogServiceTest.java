package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;

@DisplayName("CatalogService")
class CatalogServiceTest {

    private CityRepository cities;
    private CategoryRepository categories;
    private CatalogService service;

    @BeforeEach
    void setUp() {
        cities = mock(CityRepository.class);
        categories = mock(CategoryRepository.class);
        service = new CatalogService(cities, categories);
    }

    @Test
    @DisplayName("returns the cities of the repository, in its order")
    void cities() {
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        when(cities.findAllByOrderByNameAsc()).thenReturn(List.of(cassino));

        assertEquals(List.of(cassino), service.cities());
    }

    @Test
    @DisplayName("returns the categories of the repository, in its order")
    void categories() {
        Category camping = new Category("Campeggio");
        when(categories.findAllByOrderByNameAsc()).thenReturn(List.of(camping));

        assertEquals(List.of(camping), service.categories());
    }

    @Test
    @DisplayName("database down: «Servizio non disponibile», not an exception of Spring")
    void databaseDown() {
        when(cities.findAllByOrderByNameAsc()).thenThrow(new DataAccessResourceFailureException("Connection refused"));
        when(categories.findAllByOrderByNameAsc()).thenThrow(new DataAccessResourceFailureException("Connection refused"));

        assertThrows(DatabaseUnavailableException.class, () -> service.cities());
        assertThrows(DatabaseUnavailableException.class, () -> service.categories());
    }
}
