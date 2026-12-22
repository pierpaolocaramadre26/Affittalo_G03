package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidSearchException;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The rules of the deletion of a listing (Taiga task #181, user story #159):
 * {@link ListingService#delete(Item)}.
 *
 * <p>The first group, {@link TaskCases}, holds exactly the six cases listed by
 * task #181, in the same order, so they can be ticked one by one. The other
 * groups add the limits.
 *
 * <p>On H2 and not with mocks: which bookings stop the deletion, which ones are
 * rejected and what the search still finds are all decided by queries, so a
 * mock would prove nothing. As in {@link ListingUpdateH2Test}, the transaction
 * of the test is switched off ({@code NOT_SUPPORTED}): what the service commits
 * is really in the database, every check reads it again, and {@link #cleanUp()}
 * deletes it by hand.
 *
 * <p>The messages are literal strings, the exact words of the criteria: a
 * change to the text in the service would make the test fail.
 */
@DataJpaTest
@Import({ ListingService.class, SearchService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#181 ListingService.delete: eliminazione dell'annuncio (storia #159)")
class ListingDeletionH2Test {

    private static final String NOT_YOURS = "Puoi eliminare solo i tuoi annunci";
    private static final String CONFIRMED_RENTALS = "Non puoi eliminare un annuncio con noleggi confermati";

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private ListingService listings;

    @Autowired
    private SearchService search;

    @Autowired
    private AuthService auth;

    @Autowired
    private ItemRepository items;

    @Autowired
    private ItemPhotoRepository itemPhotos;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private City cassino;
    private Category diy;
    private User mario;
    private User luigi;

    /** Mario's listing, the one to delete. */
    private Item drill;

    /** Another listing of Mario: deleting the drill must not touch it. */
    private Item ladder;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        luigi = users.save(new User("Luigi", "Bianchi", "luigi@example.com", HASH, cassino));
        drill = items.save(item("Trapano Bosch"));
        ladder = items.save(item("Scala"));

        // By default the owner is logged in.
        auth.signIn(mario);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign keys.
        bookings.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    // --------------------------------------------------------------- the groups

    @Nested
    @DisplayName("Casi della task #181")
    class TaskCases {

        @Test
        @DisplayName("nessuna prenotazione: annuncio eliminato, la riga resta nel database")
        void noBookings() throws ListingException {
            Item deleted = listings.delete(drill);

            assertEquals(drill.getId(), deleted.getId());
            assertEquals(ItemStatus.DELETED, deleted.getStatus());
            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(ItemStatus.ACTIVE, statusOf(ladder), "only the listing chosen is deleted");
        }

        @Test
        @DisplayName("prenotazione confermata futura: «Non puoi eliminare un annuncio con noleggi confermati»")
        void futureConfirmedBooking() {
            Booking confirmed = future(drill, BookingStatus.CONFIRMED);

            assertRefused(CONFIRMED_RENTALS);
            assertEquals(BookingStatus.CONFIRMED, statusOf(confirmed));
        }

        @Test
        @DisplayName("prenotazione conclusa: eliminazione ammessa, la prenotazione resta conclusa")
        void completedBooking() throws ListingException {
            Booking completed = save(drill, BookingStatus.COMPLETED, LocalDate.now().minusDays(10));

            listings.delete(drill);

            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(BookingStatus.COMPLETED, statusOf(completed));
        }

        @Test
        @DisplayName("richieste in attesa: annuncio eliminato e richieste rifiutate")
        void pendingRequestsAreRejected() throws ListingException {
            Booking first = future(drill, BookingStatus.PENDING);
            Booking second = future(drill, BookingStatus.PENDING);
            Booking onTheLadder = future(ladder, BookingStatus.PENDING);

            listings.delete(drill);

            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(BookingStatus.REJECTED, statusOf(first));
            assertEquals(BookingStatus.REJECTED, statusOf(second));
            assertEquals(BookingStatus.PENDING, statusOf(onTheLadder), "the requests of other listings still wait");
        }

        @Test
        @DisplayName("utente diverso dal proprietario: «Puoi eliminare solo i tuoi annunci»")
        void anotherUser() {
            Booking pending = future(drill, BookingStatus.PENDING);
            auth.logout();
            auth.signIn(luigi);

            assertRefused(NOT_YOURS);
            assertEquals(BookingStatus.PENDING, statusOf(pending));
        }

        @Test
        @DisplayName("annuncio eliminato: assente da SearchService, con e senza filtri")
        void deletedListingIsNotFound() throws ListingException, InvalidSearchException {
            SearchFilters byKeyword = new SearchFilters("trapano", null, null, null, null, null, null);
            // Found before: otherwise "not found" after would prove nothing.
            assertEquals(List.of(ladder.getId(), drill.getId()), ids(search.filter(null, null)));
            assertEquals(List.of(drill.getId()), ids(search.search(byKeyword)));

            listings.delete(drill);

            assertEquals(List.of(ladder.getId()), ids(search.filter(null, null)));
            assertEquals(List.of(ladder.getId()), ids(search.filter(diy, cassino)));
            assertEquals(List.of(ladder.getId()), ids(search.search(SearchFilters.none())));
            assertEquals(List.of(), ids(search.search(byKeyword)));
        }
    }

    @Nested
    @DisplayName("Altri stati delle prenotazioni")
    class OtherBookingStatuses {

        @Test
        @DisplayName("noleggio in corso: rifiutata come per le confermate")
        void rentalInProgress() {
            Booking inProgress = save(drill, BookingStatus.IN_PROGRESS, LocalDate.now());

            assertRefused(CONFIRMED_RENTALS);
            assertEquals(BookingStatus.IN_PROGRESS, statusOf(inProgress));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(value = BookingStatus.class, names = { "REJECTED", "CANCELLED" })
        @DisplayName("prenotazioni già chiuse: eliminazione ammessa, lo stato non cambia")
        void closedBookings(BookingStatus closed) throws ListingException {
            Booking booking = future(drill, closed);

            listings.delete(drill);

            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(closed, statusOf(booking));
        }

        @Test
        @DisplayName("una confermata e una in attesa: rifiutata, la richiesta resta in attesa")
        void refusalLeavesThePendingRequests() {
            future(drill, BookingStatus.CONFIRMED);
            Booking pending = future(drill, BookingStatus.PENDING);

            assertRefused(CONFIRMED_RENTALS);
            assertEquals(BookingStatus.PENDING, statusOf(pending));
        }

        @Test
        @DisplayName("confermata su un altro annuncio: non blocca l'eliminazione")
        void confirmedOnAnotherListing() throws ListingException {
            future(ladder, BookingStatus.CONFIRMED);

            listings.delete(drill);

            assertEquals(ItemStatus.DELETED, statusOf(drill));
        }
    }

    @Nested
    @DisplayName("Solo il proprietario, solo una volta")
    class OnlyTheOwner {

        @Test
        @DisplayName("nessun accesso: stesso rifiuto")
        void nobodyLoggedIn() {
            auth.logout();

            assertRefused(NOT_YOURS);
        }

        @Test
        @DisplayName("annuncio già eliminato: stesso rifiuto")
        void alreadyDeleted() throws ListingException {
            listings.delete(drill);

            // drill is still ACTIVE here, as on a screen not refreshed: the
            // service must look at the database.
            ListingException refused = assertThrows(ListingException.class, () -> listings.delete(drill));

            assertEquals(NOT_YOURS, refused.getMessage());
        }

        @Test
        @DisplayName("nessun annuncio o annuncio mai salvato: stesso rifiuto")
        void noListing() {
            Item neverSaved = item("Levigatrice");

            assertEquals(NOT_YOURS,
                    assertThrows(ListingException.class, () -> listings.delete(null)).getMessage());
            assertEquals(NOT_YOURS,
                    assertThrows(ListingException.class, () -> listings.delete(neverSaved)).getMessage());
        }
    }

    @Nested
    @DisplayName("Errore del database")
    class DatabaseError {

        /**
         * The error comes <em>after</em> the UPDATEs of the item and of the
         * request have been sent: {@code flush} really writes them, then fails.
         * Only the rollback can bring back the old statuses.
         */
        @Test
        @DisplayName("errore nel salvataggio: annuncio ancora attivo e richiesta ancora in attesa")
        void errorRollsBackItemAndRequests() {
            Booking pending = future(drill, BookingStatus.PENDING);
            ItemRepository failingOnFlush = mock(ItemRepository.class);
            when(failingOnFlush.findById(any())).thenAnswer(call -> items.findById(call.getArgument(0)));
            when(failingOnFlush.save(any(Item.class))).thenAnswer(call -> items.save(call.<Item>getArgument(0)));
            doAnswer(call -> {
                items.flush();
                throw new DataAccessResourceFailureException("down");
            }).when(failingOnFlush).flush();
            ListingService service = new ListingService(failingOnFlush, itemPhotos, categories, cities, bookings,
                    auth, transactionManager);

            assertThrows(DatabaseUnavailableException.class, () -> service.delete(drill));

            assertEquals(ItemStatus.ACTIVE, statusOf(drill));
            assertEquals(BookingStatus.PENDING, statusOf(pending));
        }
    }

    // ------------------------------------------------------------------ helpers

    /** A listing of Mario in Cassino, not saved yet. */
    private Item item(String title) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), mario, diy, cassino);
    }

    /** Luigi's booking of the item for three days, starting in ten days. */
    private Booking future(Item item, BookingStatus status) {
        return save(item, status, LocalDate.now().plusDays(10));
    }

    /**
     * Saves Luigi's booking of three days in the given status. The status is
     * written directly: not every status has a method in {@link Booking} yet.
     */
    private Booking save(Item item, BookingStatus status, LocalDate start) {
        Booking booking = new Booking(item, luigi, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "status", status);
        return bookings.save(booking);
    }

    /** The status of the item as it is now in the database. */
    private ItemStatus statusOf(Item item) {
        return items.findById(item.getId()).orElseThrow().getStatus();
    }

    /** The status of the booking as it is now in the database. */
    private BookingStatus statusOf(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow().getStatus();
    }

    /** The deletion of the drill is refused with the exact message, and the listing is still active. */
    private void assertRefused(String message) {
        ListingException refused = assertThrows(ListingException.class, () -> listings.delete(drill));
        assertEquals(message, refused.getMessage());
        assertEquals(ItemStatus.ACTIVE, statusOf(drill));
    }

    /** The ids, in the same order: comparing ids keeps the failure messages short. */
    private static List<Long> ids(List<Item> found) {
        List<Long> ids = new ArrayList<>();
        for (Item item : found) {
            ids.add(item.getId());
        }
        return ids;
    }
}
