package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.ItemStatus;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * Unit tests of the edit of a listing (Taiga task #178, user story #158):
 * {@link ListingService#update(Item, PublishRequest)}.
 *
 * <p>No Spring and no database, as in {@link ListingServiceTest}: the
 * repositories, {@link AuthService} and the transaction manager are Mockito
 * mocks. The first group, {@link TaskCases}, holds exactly the six cases
 * listed by task #178, in the same order, so they can be ticked one by one.
 * The other groups add the limits.
 *
 * <p>The same cases run against the real database in
 * {@link ListingUpdateH2Test}: there "nothing changes" is read back from
 * H2; here it is checked on the calls to the repositories and on the
 * transaction (rolled back, never committed).
 *
 * <p>The cases follow also the criteria of story #158: 3 (same checks and
 * messages as the publication), 6 (bookings keep their price and deposit),
 * 7 («Modifiche salvate» only after the commit, nothing saved on error) and
 * 8 (only the owner).
 *
 * <p>The messages are literal strings, the exact words of the criteria: a
 * change to the text in the service would make the test fail.
 */
@DisplayName("#178 ListingService.update: modifica dell'annuncio (storia #158)")
class ListingUpdateTest {

    private static final String NOT_YOURS = "Puoi modificare solo i tuoi annunci";
    private static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";
    private static final String DEPOSIT_NEGATIVE = "La cauzione non può essere negativa";
    private static final String PHOTO_REQUIRED = "Aggiungi almeno una foto";
    private static final String REQUIRED = "Campo obbligatorio";

    private static final long DRILL_ID = 7L;

    @TempDir
    Path folder;

    private ItemRepository items;
    private ItemPhotoRepository itemPhotos;
    private CategoryRepository categories;
    private CityRepository cities;
    private BookingRepository bookings;
    private AuthService auth;
    private PlatformTransactionManager transactionManager;
    private ListingService service;

    private City cassino;
    private City sora;
    private Category diy;
    private Category garden;
    private User mario;
    private User luigi;

    /** Mario's listing as shown on the screen (the copy the GUI passes to update). */
    private Item onScreen;

    /** The same listing as read again from the database inside the transaction: another object. */
    private Item inDatabase;

    /** One valid JPG: the photo of every edit that is not about photos. */
    private List<Path> photos;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        itemPhotos = mock(ItemPhotoRepository.class);
        categories = mock(CategoryRepository.class);
        cities = mock(CityRepository.class);
        bookings = mock(BookingRepository.class);
        auth = mock(AuthService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        service = new ListingService(items, itemPhotos, categories, cities, bookings, auth, transactionManager);
        photos = List.of(TestPhotos.jpg(folder, "tagliasiepi.jpg"));

        cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        sora = new City("Sora", "FR", new BigDecimal("41.718000"), new BigDecimal("13.613000"));
        diy = new Category("Fai da te");
        garden = new Category("Giardino");
        // The ids are set by the database; here there is none, so we set them by hand.
        ReflectionTestUtils.setField(cassino, "id", 1L);
        ReflectionTestUtils.setField(sora, "id", 2L);
        ReflectionTestUtils.setField(diy, "id", 3L);
        ReflectionTestUtils.setField(garden, "id", 4L);
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);
        luigi = new User("Luigi", "Bianchi", "luigi@example.com", "hash", sora);
        ReflectionTestUtils.setField(mario, "id", 10L);
        ReflectionTestUtils.setField(luigi, "id", 11L);

        onScreen = drill();
        inDatabase = drill();

        // By default Mario is logged in, the listing exists, category and city exist.
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        when(items.findById(DRILL_ID)).thenReturn(Optional.of(inDatabase));
        when(categories.findById(4L)).thenReturn(Optional.of(garden));
        when(cities.findById(2L)).thenReturn(Optional.of(sora));
        // saveAndFlush gives back the item it receives, as the real repository does.
        when(items.saveAndFlush(any(Item.class))).thenAnswer(call -> call.getArgument(0));
    }

    // ------------------------------------------------------------------ helpers

    /** Mario's drill in Cassino: 8.50 euro a day, 30 euro of deposit. */
    private Item drill() {
        Item item = new Item("Trapano Bosch", "800 W", new BigDecimal("8.50"), new BigDecimal("30.00"),
                mario, diy, cassino);
        ReflectionTestUtils.setField(item, "id", DRILL_ID);
        return item;
    }

    /** The new data: a hedge trimmer in Sora, with the given price and deposit. */
    private PublishRequest edit(String price, String deposit, List<Path> chosen) {
        return new PublishRequest("Tagliasiepi Stihl", "Elettrico, 500 W", garden, sora,
                new BigDecimal(price), new BigDecimal(deposit), chosen);
    }

    /** A complete and valid edit; each test changes only what it is about. */
    private PublishRequest valid() {
        return edit("12.00", "15.00", photos);
    }

    /** Refused on a field, with the exact message, and nothing written. */
    private void assertRefused(PublishRequest request, Field field, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> service.update(onScreen, request));
        assertEquals(field, refused.getField());
        assertEquals(message, refused.getMessage());
        assertNothingWritten();
    }

    /** Refused because the user may not edit this listing, and nothing written. */
    private void assertNotYours(Item item, PublishRequest request) {
        ListingException refused = assertThrows(ListingException.class, () -> service.update(item, request));
        assertEquals(NOT_YOURS, refused.getMessage());
        assertNothingWritten();
    }

    /** No UPDATE, no DELETE and no INSERT reached the repositories. */
    private void assertNothingWritten() {
        verify(items, never()).saveAndFlush(any());
        verify(itemPhotos, never()).deleteByItemId(anyLong());
        verify(itemPhotos, never()).saveAll(anyIterable());
        assertUnchanged(inDatabase);
    }

    /** The item still has the data of {@link #drill()}. */
    private void assertUnchanged(Item item) {
        assertEquals("Trapano Bosch", item.getTitle());
        assertEquals("800 W", item.getDescription());
        assertEquals(new BigDecimal("8.50"), item.getPricePerDay());
        assertEquals(new BigDecimal("30.00"), item.getDeposit());
        assertSame(diy, item.getCategory());
        assertSame(cassino, item.getCity());
    }

    /** The photos passed to saveAll, in the order of the list. */
    @SuppressWarnings("unchecked")
    private List<ItemPhoto> savedPhotos() {
        ArgumentCaptor<Iterable<ItemPhoto>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(itemPhotos).saveAll(saved.capture());
        List<ItemPhoto> list = new ArrayList<>();
        for (ItemPhoto photo : saved.getValue()) {
            list.add(photo);
        }
        return list;
    }

    // --------------------------------------------------------------- the groups

    @Nested
    @DisplayName("Casi della task #178")
    class TaskCases {

        @Test
        @DisplayName("modifica valida: dati cambiati e salvati, foto sostituite, transazione confermata")
        void validEdit() throws ListingException {
            Item saved = service.update(onScreen, valid());

            assertSame(inDatabase, saved, "the item read again in the transaction is the one changed and saved");
            verify(items).saveAndFlush(inDatabase);
            assertEquals("Tagliasiepi Stihl", saved.getTitle());
            assertEquals("Elettrico, 500 W", saved.getDescription());
            assertEquals(new BigDecimal("12.00"), saved.getPricePerDay());
            assertEquals(new BigDecimal("15.00"), saved.getDeposit());
            assertSame(garden, saved.getCategory());
            assertSame(sora, saved.getCity());
            verify(itemPhotos).deleteByItemId(DRILL_ID);
            assertEquals(1, savedPhotos().size());
            verify(transactionManager).commit(any());
            // Criterion 7 of story #158: the text the GUI shows once update has returned.
            assertEquals("Modifiche salvate", ListingService.CHANGES_SAVED);
        }

        @Test
        @DisplayName("prezzo 0: «Il prezzo deve essere maggiore di 0», come nella pubblicazione")
        void zeroPrice() {
            assertRefused(edit("0", "15.00", photos), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }

        @Test
        @DisplayName("cauzione negativa: «La cauzione non può essere negativa», come nella pubblicazione")
        void negativeDeposit() {
            assertRefused(edit("12.00", "-1.00", photos), Field.DEPOSIT, DEPOSIT_NEGATIVE);
        }

        @Test
        @DisplayName("nessuna foto: «Aggiungi almeno una foto»")
        void noPhoto() {
            assertRefused(edit("12.00", "15.00", List.of()), Field.PHOTOS, PHOTO_REQUIRED);
        }

        @Test
        @DisplayName("utente diverso dal proprietario: «Puoi modificare solo i tuoi annunci»")
        void anotherUser() {
            when(auth.currentUser()).thenReturn(Optional.of(luigi));

            assertNotYours(onScreen, valid());
        }

        @Test
        @DisplayName("una prenotazione esistente conserva il vecchio prezzo")
        void existingBookingKeepsTheOldPrice() throws ListingException {
            Booking request = new Booking(inDatabase, luigi, LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 12));

            service.update(onScreen, edit("20.00", "50.00", photos));

            assertEquals(new BigDecimal("20.00"), inDatabase.getPricePerDay(), "the listing has the new price");
            assertEquals(new BigDecimal("8.50"), request.getPricePerDay());
            assertEquals(new BigDecimal("30.00"), request.getDeposit());
            assertEquals(0, new BigDecimal("25.50").compareTo(request.getTotal()), "8.50 x 3 days");
            verifyNoInteractions(bookings);
        }

        @Test
        @DisplayName("errore nel salvataggio delle foto: transazione annullata, dati invariati")
        void errorSavingThePhotos() {
            when(itemPhotos.saveAll(anyIterable())).thenThrow(new DataIntegrityViolationException("photo refused"));

            assertThrows(DatabaseUnavailableException.class, () -> service.update(onScreen, valid()));

            // The UPDATE and the DELETE had been sent: only the rollback undoes them.
            verify(items).saveAndFlush(inDatabase);
            verify(itemPhotos).deleteByItemId(DRILL_ID);
            verify(transactionManager).rollback(any());
            verify(transactionManager, never()).commit(any());
            assertUnchanged(onScreen);
        }
    }

    @Nested
    @DisplayName("Solo il proprietario")
    class OnlyTheOwner {

        @Test
        @DisplayName("nessun accesso: stesso rifiuto")
        void nobodyLoggedIn() {
            when(auth.currentUser()).thenReturn(Optional.empty());

            assertNotYours(onScreen, valid());
        }

        @Test
        @DisplayName("un altro utente con un modulo sbagliato legge il rifiuto, non l'errore del campo")
        void ownerIsCheckedBeforeTheForm() {
            when(auth.currentUser()).thenReturn(Optional.of(luigi));

            assertNotYours(onScreen, edit("0", "-1.00", List.of()));
        }

        @Test
        @DisplayName("nel database il proprietario è un altro (dati sullo schermo vecchi): rifiutato")
        void ownerIsCheckedAgainOnTheDatabase() {
            Item someoneElses = new Item("Trapano Bosch", "800 W", new BigDecimal("8.50"),
                    new BigDecimal("30.00"), luigi, diy, cassino);
            ReflectionTestUtils.setField(someoneElses, "id", DRILL_ID);
            when(items.findById(DRILL_ID)).thenReturn(Optional.of(someoneElses));

            ListingException refused = assertThrows(ListingException.class,
                    () -> service.update(onScreen, valid()));

            assertEquals(NOT_YOURS, refused.getMessage());
            verify(items, never()).saveAndFlush(any());
            verify(transactionManager, never()).commit(any());
        }

        @Test
        @DisplayName("annuncio eliminato nel frattempo: non si modifica più")
        void deletedListing() {
            inDatabase.delete();

            assertNotYours(onScreen, valid());
        }

        @Test
        @DisplayName("annuncio non più nel database: stesso rifiuto")
        void missingListing() {
            when(items.findById(DRILL_ID)).thenReturn(Optional.empty());

            assertNotYours(onScreen, valid());
        }

        @Test
        @DisplayName("nessun annuncio o annuncio mai salvato: stesso rifiuto")
        void noListing() {
            Item neverSaved = new Item("Trapano Bosch", null, BigDecimal.TEN, BigDecimal.ZERO, mario, diy, cassino);

            assertNotYours(null, valid());
            assertNotYours(neverSaved, valid());
        }
    }

    @Nested
    @DisplayName("Stessi controlli della pubblicazione")
    class SameChecksAsPublish {

        @Test
        @DisplayName("titolo vuoto: «Campo obbligatorio»")
        void blankTitle() {
            PublishRequest request = new PublishRequest("  ", "Elettrico", garden, sora,
                    new BigDecimal("12.00"), BigDecimal.ZERO, photos);

            assertRefused(request, Field.TITLE, REQUIRED);
        }

        @Test
        @DisplayName("sei foto: «Puoi aggiungere al massimo 5 foto»")
        void sixPhotos() {
            Path jpg = photos.get(0);

            assertRefused(edit("12.00", "15.00", List.of(jpg, jpg, jpg, jpg, jpg, jpg)),
                    Field.PHOTOS, "Puoi aggiungere al massimo 5 foto");
        }

        @Test
        @DisplayName("categoria sparita nel frattempo: «Categoria inesistente: scegline una dall'elenco»")
        void missingCategory() {
            Category gone = new Category("Sparita");
            ReflectionTestUtils.setField(gone, "id", 99L);
            when(categories.findById(99L)).thenReturn(Optional.empty());
            PublishRequest request = new PublishRequest("Tagliasiepi Stihl", null, gone, sora,
                    new BigDecimal("12.00"), BigDecimal.ZERO, photos);

            assertRefused(request, Field.CATEGORY, "Categoria inesistente: scegline una dall'elenco");
            verify(transactionManager, never()).commit(any());
        }
    }

    @Nested
    @DisplayName("Foto sostituite")
    class PhotosReplaced {

        @Test
        @DisplayName("prima si cancellano le vecchie, poi si salvano le nuove: niente conflitto sulla posizione")
        void oldPhotosDeletedBeforeTheNewOnes() throws ListingException {
            service.update(onScreen, valid());

            InOrder order = inOrder(items, itemPhotos);
            order.verify(items).saveAndFlush(inDatabase);
            order.verify(itemPhotos).deleteByItemId(DRILL_ID);
            order.verify(itemPhotos).saveAll(anyIterable());
            order.verify(itemPhotos).flush();
        }

        @Test
        @DisplayName("le nuove foto nell'ordine scelto, la prima è la copertina")
        void newPhotosInOrder() throws ListingException {
            List<Path> chosen = List.of(
                    TestPhotos.png(folder, "uno.png"),
                    TestPhotos.jpg(folder, "due.jpg"),
                    TestPhotos.jpg(folder, "tre.jpg"));

            service.update(onScreen, edit("12.00", "15.00", chosen));

            List<ItemPhoto> saved = savedPhotos();
            List<Integer> positions = new ArrayList<>();
            List<String> types = new ArrayList<>();
            for (ItemPhoto photo : saved) {
                positions.add(photo.getPosition());
                types.add(photo.getContentType());
                assertSame(inDatabase, photo.getItem());
            }
            assertEquals(List.of(0, 1, 2), positions);
            assertEquals(List.of(ItemPhoto.PNG, ItemPhoto.JPEG, ItemPhoto.JPEG), types);
        }
    }

    @Nested
    @DisplayName("Cosa non cambia")
    class WhatDoesNotChange {

        @Test
        @DisplayName("proprietario, stato e data di pubblicazione restano quelli di prima")
        void ownerStatusAndDate() throws ListingException {
            inDatabase.suspend();
            var publishedAt = inDatabase.getPublishedAt();

            Item saved = service.update(onScreen, valid());

            assertSame(mario, saved.getOwner());
            assertEquals(ItemStatus.SUSPENDED, saved.getStatus(), "a suspended listing stays suspended");
            assertEquals(publishedAt, saved.getPublishedAt(), "editing does not publish again");
        }

        @Test
        @DisplayName("la copia sullo schermo non viene toccata: cambia quella riletta dal database")
        void theCopyOnScreenIsNotChanged() throws ListingException {
            Item saved = service.update(onScreen, valid());

            assertNotSame(onScreen, saved);
            assertUnchanged(onScreen);
        }
    }

    @Nested
    @DisplayName("Database non raggiungibile")
    class DatabaseDown {

        @Test
        @DisplayName("errore nel rileggere l'annuncio: DatabaseUnavailableException, niente salvato")
        void readFails() {
            when(items.findById(DRILL_ID)).thenThrow(new DataAccessResourceFailureException("down"));

            assertThrows(DatabaseUnavailableException.class, () -> service.update(onScreen, valid()));

            verify(items, never()).saveAndFlush(any());
            verify(transactionManager, never()).commit(any());
        }
    }
}
