package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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
 * The administrator and the listings (task #212, user story #161):
 * {@link ListingService#allListings()} and {@link ListingService#delete(Item)}
 * called by an administrator.
 *
 * <p>The first group, {@link TaskCases}, holds the cases listed by task #212,
 * in the same order. On H2 and with the transaction of the test switched off,
 * as in {@link ListingDeletionH2Test}: what the service commits is really in
 * the database, and every check reads it again.
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#212 Amministratore: elenco ed eliminazione di tutti gli annunci (storia #161)")
class AdminListingDeletionH2Test {

    private static final String NOT_YOURS = "Puoi eliminare solo i tuoi annunci";

    /** A fake BCrypt hash: these tests never check a password. */
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";

    @Autowired
    private ListingService listings;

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
    private User admin;
    private User mario;
    private User luigi;

    /** Mario's listing: the administrator deletes it although it is not his. */
    private Item drill;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        User administrator = new User("Amministratore", "Affittalo", "admin@example.com", HASH, cassino);
        administrator.setAdministrator(true);
        admin = users.save(administrator);
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", HASH, cassino));
        luigi = users.save(new User("Luigi", "Bianchi", "luigi@example.com", HASH, cassino));
        drill = items.save(item("Trapano Bosch", mario));

        // By default the administrator is logged in.
        auth.signIn(admin);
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
    @DisplayName("Casi della task #212")
    class TaskCases {

        @Test
        @DisplayName("annuncio altrui con una confermata futura: eliminato, prenotazione annullata")
        void futureConfirmedIsCancelled() throws ListingException {
            Booking confirmed = save(BookingStatus.CONFIRMED, LocalDate.now().plusDays(10));

            Item deleted = listings.delete(drill);

            assertEquals(ItemStatus.DELETED, deleted.getStatus());
            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(BookingStatus.CANCELLED, statusOf(confirmed));
        }

        @Test
        @DisplayName("richiesta in attesa: annullata, non rifiutata")
        void pendingIsCancelled() throws ListingException {
            Booking pending = save(BookingStatus.PENDING, LocalDate.now().plusDays(10));

            listings.delete(drill);

            assertEquals(BookingStatus.CANCELLED, statusOf(pending));
        }

        @Test
        @DisplayName("prenotazioni già iniziate o concluse: non toccate")
        void startedOrConcludedAreKept() throws ListingException {
            LocalDate today = LocalDate.now();
            Booking startsToday = save(BookingStatus.CONFIRMED, today);
            Booking startedYesterday = save(BookingStatus.CONFIRMED, today.minusDays(1));
            Booking inProgress = save(BookingStatus.IN_PROGRESS, today.minusDays(1));
            Booking completed = save(BookingStatus.COMPLETED, today.minusDays(20));

            listings.delete(drill);

            assertEquals(ItemStatus.DELETED, statusOf(drill));
            assertEquals(BookingStatus.CONFIRMED, statusOf(startsToday));
            assertEquals(BookingStatus.CONFIRMED, statusOf(startedYesterday));
            assertEquals(BookingStatus.IN_PROGRESS, statusOf(inProgress));
            assertEquals(BookingStatus.COMPLETED, statusOf(completed));
        }

        @Test
        @DisplayName("utente normale: non può chiamare allListings")
        void normalUserCannotListEverything() {
            auth.logout();
            auth.signIn(mario);

            ListingException refused = assertThrows(ListingException.class, () -> listings.allListings());

            assertEquals(ListingService.ADMINISTRATORS_ONLY, refused.getMessage());
        }

        @Test
        @DisplayName("utente normale su annuncio altrui: ancora «Puoi eliminare solo i tuoi annunci»")
        void normalUserOnSomebodyElsesListing() {
            Booking pending = save(BookingStatus.PENDING, LocalDate.now().plusDays(10));
            auth.logout();
            auth.signIn(luigi);

            ListingException refused = assertThrows(ListingException.class, () -> listings.delete(drill));

            assertEquals(NOT_YOURS, refused.getMessage());
            assertEquals(ItemStatus.ACTIVE, statusOf(drill));
            assertEquals(BookingStatus.PENDING, statusOf(pending));
        }

        @Test
        @DisplayName("nuovo utente registrato: non è amministratore")
        void newUserIsNotAdministrator() {
            User saved = users.save(new User("Anna", "Verdi", "anna@example.com", HASH, cassino));

            assertFalse(users.findById(saved.getId()).orElseThrow().isAdministrator());
        }

        /**
         * The error comes after the UPDATEs have been sent: {@code flush}
         * really writes them, then fails. Only the rollback brings back the
         * old statuses.
         */
        @Test
        @DisplayName("errore nel salvataggio: annuncio e prenotazioni come prima")
        void errorRollsBackEverything() {
            Booking pending = save(BookingStatus.PENDING, LocalDate.now().plusDays(5));
            Booking confirmed = save(BookingStatus.CONFIRMED, LocalDate.now().plusDays(10));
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
            assertEquals(BookingStatus.CONFIRMED, statusOf(confirmed));
        }
    }

    @Nested
    @DisplayName("allListings")
    class AllListings {

        @Test
        @DisplayName("annunci di tutti, sospesi compresi, eliminati esclusi, dal più recente")
        void everyListingNotDeleted() {
            Item ladder = item("Scala", luigi);
            ladder.suspend();
            ladder = items.save(ladder);
            Item tent = items.save(item("Tenda", luigi));
            Item gone = item("Levigatrice", mario);
            gone.delete();
            items.save(gone);
            publishedAt(drill, LocalDateTime.now().minusDays(3));
            publishedAt(ladder, LocalDateTime.now().minusDays(2));
            publishedAt(tent, LocalDateTime.now().minusDays(1));

            List<Item> all = assertDoesNotRefuse();

            assertEquals(List.of(tent.getId(), ladder.getId(), drill.getId()), ids(all));
        }

        @Test
        @DisplayName("stessa data di pubblicazione: prima l'id più alto, come nell'elenco")
        void sameDateHighestIdFirst() {
            Item tent = items.save(item("Tenda", luigi));
            LocalDateTime sameMoment = LocalDateTime.now().minusHours(1).withNano(0);
            publishedAt(drill, sameMoment);
            publishedAt(tent, sameMoment);

            assertEquals(List.of(tent.getId(), drill.getId()), ids(assertDoesNotRefuse()));
        }

        @Test
        @DisplayName("nessun accesso: rifiutato")
        void nobodyLoggedIn() {
            auth.logout();

            assertThrows(ListingException.class, () -> listings.allListings());
        }
    }

    @Nested
    @DisplayName("Proprietario e amministratore")
    class OwnerAndAdministrator {

        @Test
        @DisplayName("il proprietario che elimina il suo annuncio rifiuta ancora le richieste")
        void ownerStillRejects() throws ListingException {
            Booking pending = save(BookingStatus.PENDING, LocalDate.now().plusDays(10));
            auth.logout();
            auth.signIn(mario);

            listings.delete(drill);

            assertEquals(BookingStatus.REJECTED, statusOf(pending));
        }

        @Test
        @DisplayName("le prenotazioni di altri annunci non cambiano")
        void otherListingsUntouched() throws ListingException {
            Item tent = items.save(item("Tenda", luigi));
            Booking onTheTent = new Booking(tent, mario, LocalDate.now().plusDays(10), LocalDate.now().plusDays(12));
            onTheTent = bookings.save(onTheTent);

            listings.delete(drill);

            assertEquals(ItemStatus.ACTIVE, statusOf(tent));
            assertEquals(BookingStatus.PENDING, statusOf(onTheTent));
        }
    }

    // ------------------------------------------------------------------ helpers

    private Item item(String title, User owner) {
        return new Item(title, null, new BigDecimal("8.50"), new BigDecimal("30.00"), owner, diy, cassino);
    }

    /**
     * Saves Luigi's booking of the drill for three days in the given status.
     * The status is written directly, as in {@link ListingDeletionH2Test}:
     * the dates of a rental already started could not be requested today.
     */
    private Booking save(BookingStatus status, LocalDate start) {
        Booking booking = new Booking(drill, luigi, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "status", status);
        return bookings.save(booking);
    }

    /** Moves the publication date, so the order of the list does not depend on the speed of the test. */
    private void publishedAt(Item item, LocalDateTime when) {
        Item current = items.findById(item.getId()).orElseThrow();
        ReflectionTestUtils.setField(current, "publishedAt", when);
        items.save(current);
    }

    private List<Item> assertDoesNotRefuse() {
        try {
            return listings.allListings();
        } catch (ListingException refused) {
            throw new AssertionError("the administrator was refused: " + refused.getMessage(), refused);
        }
    }

    private ItemStatus statusOf(Item item) {
        return items.findById(item.getId()).orElseThrow().getStatus();
    }

    private BookingStatus statusOf(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow().getStatus();
    }

    private static List<Long> ids(List<Item> found) {
        List<Long> ids = new ArrayList<>();
        for (Item item : found) {
            ids.add(item.getId());
        }
        return ids;
    }
}
