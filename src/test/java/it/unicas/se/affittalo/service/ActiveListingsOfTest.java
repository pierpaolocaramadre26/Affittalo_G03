package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

@DisplayName("ListingService.activeListingsOf (task #183)")
class ActiveListingsOfTest {

    private ItemRepository items;
    private AuthService auth;
    private ListingService service;
    private User mario;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        auth = mock(AuthService.class);
        service = new ListingService(items, mock(ItemPhotoRepository.class), mock(CategoryRepository.class),
                mock(CityRepository.class), auth, mock(PlatformTransactionManager.class));
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        ReflectionTestUtils.setField(mario, "id", 7L);
    }

    @Test
    @DisplayName("asks the repository for the ACTIVE items of the owner and returns them as they are")
    void activeItemsOfTheOwner() {
        Item drill = new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario,
                new Category("Fai da te"), mario.getCity());
        List<Item> found = List.of(drill);
        when(items.findByOwnerIdAndStatusOrderByPublishedAtDesc(7L, ItemStatus.ACTIVE)).thenReturn(found);

        assertSame(found, service.activeListingsOf(mario));
    }

    @Test
    @DisplayName("works without anybody logged in")
    void noLoginNeeded() {
        when(items.findByOwnerIdAndStatusOrderByPublishedAtDesc(7L, ItemStatus.ACTIVE)).thenReturn(List.of());

        assertEquals(List.of(), service.activeListingsOf(mario));
        verify(auth, never()).currentUser();
    }

    @Test
    @DisplayName("no owner, or an owner never saved: empty list and no query")
    void noOwner() {
        User unsaved = new User("Luca", "Verdi", "luca@example.com", "hash", mario.getCity());

        assertEquals(List.of(), service.activeListingsOf(null));
        assertEquals(List.of(), service.activeListingsOf(unsaved));
        verify(items, never()).findByOwnerIdAndStatusOrderByPublishedAtDesc(anyLong(), any());
    }

    @Test
    @DisplayName("database not reachable: DatabaseUnavailableException with the usual message")
    void databaseDown() {
        when(items.findByOwnerIdAndStatusOrderByPublishedAtDesc(7L, ItemStatus.ACTIVE))
                .thenThrow(new DataAccessResourceFailureException("down"));

        DatabaseUnavailableException error =
                assertThrows(DatabaseUnavailableException.class, () -> service.activeListingsOf(mario));
        assertEquals(DatabaseUnavailableException.MESSAGE, error.getMessage());
    }
}
