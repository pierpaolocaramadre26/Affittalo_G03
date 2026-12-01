package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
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
    @DisplayName("database down: «Servizio non disponibile», not an exception of Spring")
    void databaseDown() {
        when(items.findActiveByCategoryAndCity(any(), any()))
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        DatabaseUnavailableException error = assertThrows(DatabaseUnavailableException.class,
                () -> service.filter(null, null));
        assertEquals("Servizio non disponibile, riprova più tardi", error.getMessage());
    }
}
