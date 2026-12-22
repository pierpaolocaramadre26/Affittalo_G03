package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.InvalidSearchException.Field;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

@DisplayName("SearchService: keyword, dates and maximum price")
class SearchServiceFiltersTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);

    private ItemRepository items;
    private AvailabilityRepository availabilities;
    private BookingRepository bookings;
    private SearchService service;

    private Item drill;
    private Item tent;
    private Item bike;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        availabilities = mock(AvailabilityRepository.class);
        bookings = mock(BookingRepository.class);
        service = new SearchService(items, mock(ItemPhotoRepository.class), availabilities, bookings);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        User mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        Category diy = new Category("Fai da te");
        drill = item(1L, "Trapano Bosch", "Avvitatore a batteria", "8.50", mario, diy, cassino);
        tent = item(2L, "Tenda 4 posti", "Tenda da campeggio con zanzariera", "15.00", mario, diy, cassino);
        bike = item(3L, "Bicicletta", null, "20.00", mario, diy, cassino);

        when(items.findActiveByCategoryAndCity(null, null)).thenReturn(List.of(drill, tent, bike));
        when(availabilities.findByItemIdInOrderByStartDateAsc(any())).thenReturn(List.of());
        when(bookings.findItemIdsBookedBetween(any(), any(), any(), any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("no filter: every active item")
    void noFilter() throws InvalidSearchException {
        assertEquals(List.of(drill, tent, bike), service.search(SearchFilters.none()));
        assertEquals(List.of(drill, tent, bike), service.search(null));
    }

    @Nested
    @DisplayName("criterion 5: keyword")
    class Keyword {

        @ParameterizedTest(name = "«{0}»")
        @CsvSource(delimiter = '|', textBlock = """
                trapano      | 1
                TRAPANO      | 1
                '  tenda  '  | 2
                batteria     | 1
                zanzariera   | 2
                cicl         | 3
                """)
        @DisplayName("is searched in title and description, ignoring case and spaces")
        void found(String keyword, long expectedId) throws InvalidSearchException {
            List<Item> found = service.search(new SearchFilters(keyword, null, null, null, null, null, null));

            assertEquals(1, found.size());
            assertEquals(expectedId, found.get(0).getId());
        }

        @Test
        @DisplayName("a word that is nowhere gives an empty list")
        void notFound() throws InvalidSearchException {
            assertEquals(List.of(), service.search(new SearchFilters("canoa", null, null, null, null, null, null)));
        }

        @Test
        @DisplayName("a blank keyword is ignored")
        void blankIgnored() throws InvalidSearchException {
            assertEquals(3, service.search(new SearchFilters("   ", null, null, null, null, null, null)).size());
        }
    }

    @Nested
    @DisplayName("criterion 6: dates")
    class Dates {

        @Test
        @DisplayName("only items available every day of the interval and without a confirmed booking")
        void availableAndFree() throws InvalidSearchException {
            when(availabilities.findByItemIdInOrderByStartDateAsc(any())).thenReturn(List.of(
                    new Availability(drill, DAY, DAY.plusDays(10)),
                    new Availability(tent, DAY, DAY.plusDays(10)),
                    new Availability(bike, DAY.plusDays(3), DAY.plusDays(10))));
            when(bookings.findItemIdsBookedBetween(List.of(1L, 2L, 3L), DAY.plusDays(1), DAY.plusDays(2),
                    BookingService.BLOCKING_STATUSES)).thenReturn(List.of(2L));

            List<Item> found = service.search(new SearchFilters(null, DAY.plusDays(1), DAY.plusDays(2), null, null, null, null));

            assertEquals(List.of(drill), found);
        }

        @Test
        @DisplayName("two adjacent periods cover the interval")
        void adjacentPeriods() throws InvalidSearchException {
            when(availabilities.findByItemIdInOrderByStartDateAsc(any())).thenReturn(List.of(
                    new Availability(bike, DAY, DAY.plusDays(2)),
                    new Availability(bike, DAY.plusDays(3), DAY.plusDays(6))));

            assertEquals(List.of(bike), service.search(new SearchFilters(null, DAY.plusDays(1), DAY.plusDays(5), null, null, null, null)));
        }

        @Test
        @DisplayName("a single day is a valid interval")
        void singleDay() throws InvalidSearchException {
            when(availabilities.findByItemIdInOrderByStartDateAsc(any()))
                    .thenReturn(List.of(new Availability(bike, DAY, DAY)));

            assertEquals(List.of(bike), service.search(new SearchFilters(null, DAY, DAY, null, null, null, null)));
        }

        @Test
        @DisplayName("periods and bookings are read with one query each, whatever the number of items")
        void twoQueries() throws InvalidSearchException {
            service.search(new SearchFilters(null, DAY, DAY.plusDays(1), null, null, null, null));

            verify(availabilities).findByItemIdInOrderByStartDateAsc(List.of(1L, 2L, 3L));
            verify(availabilities, never()).findByItemIdOrderByStartDateAsc(anyLong());
            verify(bookings).findItemIdsBookedBetween(List.of(1L, 2L, 3L), DAY, DAY.plusDays(1),
                    BookingService.BLOCKING_STATUSES);
        }

        @Test
        @DisplayName("«Al» before «Dal»: Intervallo di date non valido")
        void toBeforeFrom() {
            assertRefused(new SearchFilters(null, DAY, DAY.minusDays(1), null, null, null, null),
                    Field.TO, "Intervallo di date non valido");
        }

        @Test
        @DisplayName("only «Dal»: Indica entrambe le date")
        void onlyFrom() {
            assertRefused(new SearchFilters(null, DAY, null, null, null, null, null), Field.TO, "Indica entrambe le date");
        }

        @Test
        @DisplayName("only «Al»: Indica entrambe le date")
        void onlyTo() {
            assertRefused(new SearchFilters(null, null, DAY, null, null, null, null), Field.FROM, "Indica entrambe le date");
        }
    }

    @Nested
    @DisplayName("criterion 7: maximum price")
    class MaxPrice {

        @ParameterizedTest(name = "fino a {0} euro: {1} risultati")
        @CsvSource(delimiter = '|', textBlock = """
                8.49  | 0
                8.50  | 1
                15    | 2
                100   | 3
                """)
        @DisplayName("keeps the items with a price per day not above the maximum")
        void upToMax(String max, int expected) throws InvalidSearchException {
            List<Item> found = service.search(new SearchFilters(null, null, null, null, new BigDecimal(max), null, null));

            assertEquals(expected, found.size());
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({ "0", "-1" })
        @DisplayName("zero or negative is refused")
        void notPositive(String max) {
            assertRefused(new SearchFilters(null, null, null, null, new BigDecimal(max), null, null),
                    Field.MAX_PRICE, "Il prezzo massimo deve essere maggiore di 0");
        }
    }

    @Test
    @DisplayName("all the filters together, with category and city passed to the repository")
    void allTogether() throws InvalidSearchException {
        Category diy = drill.getCategory();
        City cassino = drill.getCity();
        ReflectionTestUtils.setField(diy, "id", 4L);
        ReflectionTestUtils.setField(cassino, "id", 9L);
        when(items.findActiveByCategoryAndCity(4L, 9L)).thenReturn(List.of(drill, tent));
        when(availabilities.findByItemIdInOrderByStartDateAsc(List.of(1L)))
                .thenReturn(List.of(new Availability(drill, DAY, DAY.plusDays(5))));

        List<Item> found = service.search(new SearchFilters("bosch", DAY, DAY.plusDays(2), null, new BigDecimal("10"), diy, cassino));

        assertEquals(List.of(drill), found);
    }

    @Test
    @DisplayName("database down: the service is reported as unavailable")
    void databaseDown() {
        when(availabilities.findByItemIdInOrderByStartDateAsc(any()))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertThrows(DatabaseUnavailableException.class,
                () -> service.search(new SearchFilters(null, DAY, DAY, null, null, null, null)));
    }

    private void assertRefused(SearchFilters filters, Field field, String message) {
        InvalidSearchException error = assertThrows(InvalidSearchException.class, () -> service.search(filters));

        assertEquals(field, error.getField());
        assertEquals(message, error.getMessage());
        verify(items, never()).findActiveByCategoryAndCity(any(), any());
    }

    private static Item item(Long id, String title, String description, String price,
                             User owner, Category category, City city) {
        Item item = new Item(title, description, new BigDecimal(price), BigDecimal.ZERO, owner, category, city);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
