package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.InvalidSearchException.Field;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.BookingStatus;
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
 *
 * <p>Since task #111 the nested class {@code Search} checks the search by
 * keyword, dates and maximum price, case by case as the task lists them.
 */
@DisplayName("SearchService")
class SearchServiceTest {

    private ItemRepository items;
    private ItemPhotoRepository photos;
    private AvailabilityRepository availabilities;
    private BookingRepository bookings;
    private SearchService service;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        photos = mock(ItemPhotoRepository.class);
        availabilities = mock(AvailabilityRepository.class);
        bookings = mock(BookingRepository.class);
        service = new SearchService(items, photos, availabilities, bookings);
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

    // ------------------------------------------------------------------
    // Search by keyword, dates and maximum price (task #111, user story #9)
    // ------------------------------------------------------------------

    /**
     * The cases of task #111 on {@link SearchService#search}, with mock
     * repositories: here only the logic of the service is checked (the same
     * cases run on a real H2 database in {@code ItemFilterQueryTest}).
     *
     * <p>The data (December 2026, both dates of a period included):
     * <pre>
     *   id  item           price  description                            available   bookings
     *   1   Trapano         8.50  Avvitatore a batteria con due punte    1-31        CONFIRMED 10-12
     *   2   Scala          12.00  Scala in alluminio, cinque gradini     1-20        PENDING 10-12
     *   3   Tenda          15.00  Quattro posti, con zanzariera          5-15        none
     *   4   Sacco a pelo    6.00  Caldo, sta comodo nella tenda          1-31        none
     * </pre>
     *
     * <p>The booking mock answers as the database would: it returns the items
     * with a booking that shares at least one day with the dates <b>and</b>
     * whose state is among the ones the service asks for. So "CONFIRMED hides,
     * PENDING does not" really depends on what the service passes.
     */
    @Nested
    @DisplayName("search by keyword, dates and maximum price (task #111)")
    class Search {

        private Item drill;
        private Item ladder;
        private Item tent;
        private Item sleepingBag;

        /** The bookings "in the database": item, first day, last day, state. */
        private final List<FakeBooking> booked = new ArrayList<>();

        private record FakeBooking(Item item, int fromDay, int toDay, BookingStatus status) {
        }

        @BeforeEach
        void setUp() {
            drill = item(1L, "Trapano", "Avvitatore a batteria con due punte", "8.50");
            ladder = item(2L, "Scala", "Scala in alluminio, cinque gradini", "12.00");
            tent = item(3L, "Tenda", "Quattro posti, con zanzariera", "15.00");
            sleepingBag = item(4L, "Sacco a pelo", "Caldo, sta comodo nella tenda", "6.00");

            when(items.findActiveByCategoryAndCity(null, null)).thenReturn(List.of(drill, ladder, tent, sleepingBag));
            when(availabilities.findByItemIdInOrderByStartDateAsc(any())).thenReturn(List.of(
                    new Availability(drill, dec(1), dec(31)),
                    new Availability(ladder, dec(1), dec(20)),
                    new Availability(tent, dec(5), dec(15)),
                    new Availability(sleepingBag, dec(1), dec(31))));

            booked.add(new FakeBooking(drill, 10, 12, BookingStatus.CONFIRMED));
            booked.add(new FakeBooking(ladder, 10, 12, BookingStatus.PENDING));
            when(bookings.findItemIdsBookedBetween(any(), any(), any(), any())).thenAnswer(call -> {
                LocalDate from = call.getArgument(1);
                LocalDate to = call.getArgument(2);
                Collection<BookingStatus> statuses = call.getArgument(3);
                List<Long> bookedIds = new ArrayList<>();
                for (FakeBooking b : booked) {
                    // Same overlap test as the query: start <= to and end >= from.
                    boolean overlaps = !dec(b.fromDay()).isAfter(to) && !dec(b.toDay()).isBefore(from);
                    if (statuses.contains(b.status()) && overlaps) {
                        bookedIds.add(b.item().getId());
                    }
                }
                return bookedIds;
            });
        }

        private List<String> search(String keyword, LocalDate from, LocalDate to, String maxPrice)
                throws InvalidSearchException {
            BigDecimal max = amount(maxPrice);
            return titles(service.search(new SearchFilters(keyword, from, to, null, max, null, null)));
        }

        private List<String> between(int fromDay, int toDay) throws InvalidSearchException {
            return search(null, dec(fromDay), dec(toDay), null);
        }

        @Test
        @DisplayName("word in the title")
        void wordInTitle() throws InvalidSearchException {
            assertEquals(List.of("Scala"), search("scala", null, null, null));
            assertEquals(List.of("Trapano"), search("trap", null, null, null));
        }

        @Test
        @DisplayName("word in the description")
        void wordInDescription() throws InvalidSearchException {
            assertEquals(List.of("Scala"), search("alluminio", null, null, null));
            assertEquals(List.of("Sacco a pelo", "Tenda"), search("tenda", null, null, null));
        }

        @Test
        @DisplayName("different capital letters, and spaces around the word, change nothing")
        void differentCase() throws InvalidSearchException {
            assertEquals(List.of("Trapano"), search("TRAPANO", null, null, null));
            assertEquals(List.of("Trapano"), search("  tRaPaNo ", null, null, null));
            assertEquals(List.of("Trapano"), search("BATTERIA", null, null, null));
        }

        @Test
        @DisplayName("dates covered by one period: found, the ends of the period included")
        void datesCoveredByPeriod() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"), between(6, 9));
            assertTrue(between(5, 15).contains("Tenda"));
        }

        @Test
        @DisplayName("dates covered only in part: not found")
        void datesCoveredInPart() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Scala", "Trapano"), between(14, 16));
            assertEquals(List.of("Sacco a pelo", "Scala", "Trapano"), between(4, 6));
        }

        @Test
        @DisplayName("item with a confirmed booking on those dates: not found")
        void confirmedBookingExcludes() throws InvalidSearchException {
            assertFalse(between(10, 12).contains("Trapano"));
            assertFalse(between(12, 14).contains("Trapano"));
            assertTrue(between(13, 14).contains("Trapano"));
        }

        @Test
        @DisplayName("booking only «In attesa»: still found, because the service asks only for the blocking states")
        void pendingBookingIncluded() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda"), between(10, 12));

            // What the service asked to the database: CONFIRMED yes, PENDING no.
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Collection<BookingStatus>> statuses = ArgumentCaptor.forClass(Collection.class);
            verify(bookings).findItemIdsBookedBetween(any(), any(), any(), statuses.capture());
            assertTrue(statuses.getValue().contains(BookingStatus.CONFIRMED));
            assertFalse(statuses.getValue().contains(BookingStatus.PENDING));
        }

        @Test
        @DisplayName("maximum price: the limit itself included")
        void maxPrice() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Trapano"), search(null, null, null, "8.50"));
            assertEquals(List.of("Sacco a pelo"), search(null, null, null, "8.49"));
        }

        @Test
        @DisplayName("together with «Categoria» and «Città»: their ids go to the repository, the rest is filtered after")
        void withCategoryAndCity() throws InvalidSearchException {
            // The repository already gives only the items of category 3 and city 7.
            when(items.findActiveByCategoryAndCity(3L, 7L)).thenReturn(List.of(drill, ladder));

            List<Item> found = service.search(new SearchFilters("a", dec(10), dec(12), null, new BigDecimal("12"),
                    category(3L), city(7L)));

            // Trapano is booked 10-12: only Scala remains.
            assertEquals(List.of(ladder), found);
            verify(items).findActiveByCategoryAndCity(3L, 7L);
        }

        @Test
        @DisplayName("dates inverted: «Intervallo di date non valido», and no query at all")
        void invertedDates() {
            InvalidSearchException error = assertThrows(InvalidSearchException.class,
                    () -> search(null, dec(12), dec(10), null));

            assertEquals(Field.TO, error.getField());
            assertEquals("Intervallo di date non valido", error.getMessage());
            verify(items, never()).findActiveByCategoryAndCity(any(), any());
        }

        @Test
        @DisplayName("only one date: «Indica entrambe le date» on the empty field, and no query at all")
        void onlyOneDate() {
            InvalidSearchException onlyFrom = assertThrows(InvalidSearchException.class,
                    () -> search(null, dec(10), null, null));
            assertEquals(Field.TO, onlyFrom.getField());
            assertEquals("Indica entrambe le date", onlyFrom.getMessage());

            InvalidSearchException onlyTo = assertThrows(InvalidSearchException.class,
                    () -> search(null, null, dec(10), null));
            assertEquals(Field.FROM, onlyTo.getField());
            assertEquals("Indica entrambe le date", onlyTo.getMessage());

            verify(items, never()).findActiveByCategoryAndCity(any(), any());
        }

        @Test
        @DisplayName("the same day as «Dal» and «Al»: a valid one-day rental")
        void oneDayRental() throws InvalidSearchException {
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda"), between(11, 11));
            assertEquals(List.of("Sacco a pelo", "Scala", "Tenda", "Trapano"), between(15, 15));
        }

        private static LocalDate dec(int day) {
            return LocalDate.of(2026, 12, day);
        }

        private static List<String> titles(List<Item> found) {
            List<String> titles = new ArrayList<>();
            for (Item item : found) {
                titles.add(item.getTitle());
            }
            Collections.sort(titles);
            return titles;
        }

        private static Item item(long id, String title, String description, String price) {
            Item item = SearchServiceTest.item(id);
            ReflectionTestUtils.setField(item, "title", title);
            ReflectionTestUtils.setField(item, "description", description);
            ReflectionTestUtils.setField(item, "pricePerDay", new BigDecimal(price));
            return item;
        }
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

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
