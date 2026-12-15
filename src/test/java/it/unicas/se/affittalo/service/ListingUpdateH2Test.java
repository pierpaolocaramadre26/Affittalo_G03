package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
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
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The edit of a listing and of its photos (Taiga task #177, user story #158).
 *
 * <p>"Finito quando: dati e foto cambiano solo se tutto è valido, e in caso
 * d'errore non resta salvato niente." So every refusal checks that the
 * listing in the database still has its old data <em>and</em> its old
 * photos, byte by byte.
 *
 * <p>As in {@link PhotoRulesTest}: H2, the real service, the real
 * transaction; the transaction of the test is switched off
 * ({@code NOT_SUPPORTED}), so what the service commits is really in the
 * database and {@link #cleanUp()} deletes it by hand. The messages are
 * literal strings, the exact words of the criteria.
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#177 Modifica dell'annuncio e delle foto (storia #158)")
class ListingUpdateH2Test {

    private static final String NOT_YOURS = "Puoi modificare solo i tuoi annunci";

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
    private City sora;
    private Category diy;
    private Category garden;
    private User mario;
    private User luigi;

    /** Mario's listing, published with one photo (trapano.jpg) before each test. */
    private Item drill;

    @BeforeEach
    void setUp() throws Exception {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        sora = cities.save(new City("Sora", "FR", new BigDecimal("41.718000"), new BigDecimal("13.613000")));
        diy = categories.save(new Category("Fai da te"));
        garden = categories.save(new Category("Giardino"));
        String hash = "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy";
        mario = users.save(new User("Mario", "Rossi", "mario@example.com", hash, cassino));
        luigi = users.save(new User("Luigi", "Bianchi", "luigi@example.com", hash, sora));

        auth.signIn(mario);
        drill = listings.publish(new PublishRequest("Trapano Bosch", "800 W", diy, cassino,
                new BigDecimal("8.50"), new BigDecimal("30.00"), List.of(resource("trapano.jpg"))));
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign keys.
        bookings.deleteAll();
        itemPhotos.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    /* ------------------------------------------------------------ modifica valida */

    @Test
    @DisplayName("dati validi: titolo, descrizione, prezzo, cauzione, categoria e città cambiano")
    void validEditChangesTheData() throws Exception {
        listings.update(drill, edit(new BigDecimal("12.00"), List.of(resource("bicicletta.png"))));

        Item saved = reload();
        assertEquals("Tagliasiepi Stihl", saved.getTitle());
        assertEquals("Elettrico, 500 W", saved.getDescription());
        assertEquals(0, new BigDecimal("12.00").compareTo(saved.getPricePerDay()));
        assertEquals(0, new BigDecimal("15.00").compareTo(saved.getDeposit()));
        assertEquals(garden.getId(), saved.getCategory().getId());
        assertEquals(sora.getId(), saved.getCity().getId());
        assertEquals(1, items.count(), "the edit changes the listing, it does not add a new one");
    }

    @Test
    @DisplayName("foto sostituite: le vecchie spariscono, le nuove nell'ordine scelto, la prima è la copertina")
    void validEditReplacesThePhotos() throws Exception {
        List<Path> chosen = List.of(resource("bicicletta.png"), resource("trapano.jpg"), resource("bicicletta.png"));

        listings.update(drill, edit(new BigDecimal("12.00"), chosen));

        List<ItemPhoto> saved = photosOfDrill();
        assertEquals(3, saved.size());
        for (int position = 0; position < chosen.size(); position++) {
            assertEquals(position, saved.get(position).getPosition());
            assertArrayEquals(Files.readAllBytes(chosen.get(position)), saved.get(position).getData());
        }
        assertTrue(saved.get(0).isCover());
        assertEquals(ItemPhoto.PNG, saved.get(0).getContentType(), "the new cover is the PNG");
        assertEquals(3, itemPhotos.count(), "no old photo is left in the table");
    }

    @Test
    @DisplayName("stato, data di pubblicazione e proprietario non cambiano")
    void keepsStatusDateAndOwner() throws Exception {
        LocalDateTime publishedAt = reload().getPublishedAt();

        listings.update(drill, edit(new BigDecimal("12.00"), List.of(resource("trapano.jpg"))));

        Item saved = reload();
        assertEquals(ItemStatus.ACTIVE, saved.getStatus());
        assertEquals(publishedAt.truncatedTo(ChronoUnit.MILLIS), saved.getPublishedAt().truncatedTo(ChronoUnit.MILLIS));
        assertEquals(mario.getId(), saved.getOwner().getId());
    }

    @Test
    @DisplayName("le prenotazioni già fatte tengono prezzo, cauzione e totale di prima")
    void bookingsKeepTheirAmounts() throws Exception {
        Booking request = bookings.save(new Booking(reload(), luigi,
                LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 12)));

        listings.update(drill, edit(new BigDecimal("20.00"), List.of(resource("trapano.jpg"))));

        Booking after = bookings.findById(request.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("8.50").compareTo(after.getPricePerDay()));
        assertEquals(0, new BigDecimal("30.00").compareTo(after.getDeposit()));
        assertEquals(0, new BigDecimal("25.50").compareTo(after.getTotal()), "8.50 x 3 days");
    }

    /* ------------------------------------------------------------ solo il proprietario */

    @Test
    @DisplayName("un altro utente: «Puoi modificare solo i tuoi annunci», niente cambia")
    void anotherUserIsRefused() throws Exception {
        auth.logout();
        auth.signIn(luigi);

        ListingException refused = assertThrows(ListingException.class,
                () -> listings.update(drill, edit(new BigDecimal("1.00"), List.of(resource("bicicletta.png")))));

        assertEquals(NOT_YOURS, refused.getMessage());
        assertNothingChanged();
    }

    @Test
    @DisplayName("nessun accesso: stesso rifiuto, niente cambia")
    void nobodyLoggedInIsRefused() throws Exception {
        auth.logout();

        ListingException refused = assertThrows(ListingException.class,
                () -> listings.update(drill, edit(new BigDecimal("1.00"), List.of(resource("bicicletta.png")))));

        assertEquals(NOT_YOURS, refused.getMessage());
        assertNothingChanged();
    }

    @Test
    @DisplayName("annuncio eliminato nel frattempo: non si modifica più")
    void deletedListingIsRefused() throws Exception {
        listings.delete(drill);

        ListingException refused = assertThrows(ListingException.class,
                () -> listings.update(drill, edit(new BigDecimal("12.00"), List.of(resource("bicicletta.png")))));

        assertEquals(NOT_YOURS, refused.getMessage());
        assertEquals(ItemStatus.DELETED, reload().getStatus());
        assertEquals("Trapano Bosch", reload().getTitle());
    }

    /* ------------------------------------------- stessi controlli di publish, stessi messaggi */

    @Test
    @DisplayName("prezzo 0: «Il prezzo deve essere maggiore di 0», niente cambia")
    void zeroPriceIsRefused() throws Exception {
        assertRefused(edit(BigDecimal.ZERO, List.of(resource("bicicletta.png"))),
                Field.PRICE_PER_DAY, "Il prezzo deve essere maggiore di 0");
    }

    @Test
    @DisplayName("cauzione negativa: «La cauzione non può essere negativa», niente cambia")
    void negativeDepositIsRefused() throws Exception {
        PublishRequest request = new PublishRequest("Tagliasiepi Stihl", "Elettrico, 500 W", garden, sora,
                new BigDecimal("12.00"), new BigDecimal("-1"), List.of(resource("bicicletta.png")));

        assertRefused(request, Field.DEPOSIT, "La cauzione non può essere negativa");
    }

    @Test
    @DisplayName("titolo vuoto: «Campo obbligatorio», niente cambia")
    void blankTitleIsRefused() throws Exception {
        PublishRequest request = new PublishRequest("  ", "Elettrico, 500 W", garden, sora,
                new BigDecimal("12.00"), BigDecimal.ZERO, List.of(resource("bicicletta.png")));

        assertRefused(request, Field.TITLE, "Campo obbligatorio");
    }

    @Test
    @DisplayName("nessuna foto: «Aggiungi almeno una foto», resta la foto di prima")
    void noPhotoIsRefused() {
        assertRefused(edit(new BigDecimal("12.00"), List.of()), Field.PHOTOS, "Aggiungi almeno una foto");
    }

    @Test
    @DisplayName("sei foto: «Puoi aggiungere al massimo 5 foto», niente cambia")
    void sixPhotosAreRefused() {
        Path jpg = resource("trapano.jpg");

        assertRefused(edit(new BigDecimal("12.00"), List.of(jpg, jpg, jpg, jpg, jpg, jpg)),
                Field.PHOTOS, "Puoi aggiungere al massimo 5 foto");
    }

    @Test
    @DisplayName("GIF: «Formato non supportato, usa JPG o PNG», niente cambia")
    void gifIsRefused() {
        assertRefused(edit(new BigDecimal("12.00"), List.of(resource("bicicletta.png"), resource("lampada.gif"))),
                Field.PHOTOS, "Formato non supportato, usa JPG o PNG");
    }

    @Test
    @DisplayName("errore sulla terza foto: né i dati né le foto cambiano")
    void errorOnThirdPhotoChangesNothing() {
        List<Path> chosen = List.of(resource("bicicletta.png"), resource("trapano.jpg"), resource("non-una-foto.jpg"));

        assertRefused(edit(new BigDecimal("12.00"), chosen), Field.PHOTOS, "Impossibile leggere la foto");
    }

    @Test
    @DisplayName("categoria inesistente: «Categoria inesistente: scegline una dall'elenco», niente cambia")
    void missingCategoryIsRefused() throws Exception {
        Category gone = categories.save(new Category("Sparita"));
        categories.delete(gone);
        PublishRequest request = new PublishRequest("Tagliasiepi Stihl", "Elettrico, 500 W", gone, sora,
                new BigDecimal("12.00"), BigDecimal.ZERO, List.of(resource("bicicletta.png")));

        assertRefused(request, Field.CATEGORY, "Categoria inesistente: scegline una dall'elenco");
    }

    /* --------------------------------------------- errore del database: tutto annullato */

    /**
     * The hardest case: the error comes from the database, <em>after</em> the
     * item has been updated (UPDATE sent), the old photo deleted (DELETE sent)
     * and two new photos written (INSERT sent). Only {@code saveAll} of the
     * photos is replaced, as in {@link PhotoRulesTest}: it writes the first
     * two photos for real, then fails on the third. Only the rollback can
     * bring back the old data and the old photo.
     */
    @Test
    @DisplayName("errore del database sulla terza foto: tornano i dati e la foto di prima")
    void databaseErrorRollsBackDataAndPhotos() throws Exception {
        ItemPhotoRepository failingOnThird = mock(ItemPhotoRepository.class);
        when(failingOnThird.deleteByItemId(any())).thenAnswer(call -> itemPhotos.deleteByItemId(call.getArgument(0)));
        when(failingOnThird.saveAll(anyIterable())).thenAnswer(call -> {
            List<ItemPhoto> rows = new ArrayList<>();
            Iterable<ItemPhoto> all = call.getArgument(0);
            for (ItemPhoto photo : all) {
                rows.add(photo);
            }
            itemPhotos.saveAll(rows.subList(0, 2));
            itemPhotos.flush();
            throw new DataIntegrityViolationException("third photo refused");
        });
        ListingService service = new ListingService(items, failingOnThird, categories, cities, bookings, auth,
                transactionManager);
        List<Path> chosen = List.of(resource("bicicletta.png"), resource("bicicletta.png"), resource("bicicletta.png"));

        assertThrows(DatabaseUnavailableException.class,
                () -> service.update(drill, edit(new BigDecimal("12.00"), chosen)));

        assertNothingChanged();
    }

    /* ------------------------------------------------------------ helpers */

    /** The new data of the form: a hedge trimmer in Sora, with the given price and photos. */
    private PublishRequest edit(BigDecimal price, List<Path> photos) {
        return new PublishRequest("Tagliasiepi Stihl", "Elettrico, 500 W", garden, sora, price,
                new BigDecimal("15.00"), photos);
    }

    /** Mario's listing as it is now in the database. */
    private Item reload() {
        return items.findById(drill.getId()).orElseThrow();
    }

    private List<ItemPhoto> photosOfDrill() {
        return itemPhotos.findByItemIdOrderByPositionAsc(drill.getId());
    }

    /** Refused with the given field and message, and the listing exactly as before. */
    private void assertRefused(PublishRequest request, Field field, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> listings.update(drill, request));
        assertEquals(field, refused.getField());
        assertEquals(message, refused.getMessage());
        assertNothingChanged();
    }

    /** The data and the only photo of {@link #setUp()}, untouched. */
    private void assertNothingChanged() {
        Item saved = reload();
        assertEquals("Trapano Bosch", saved.getTitle());
        assertEquals("800 W", saved.getDescription());
        assertEquals(0, new BigDecimal("8.50").compareTo(saved.getPricePerDay()));
        assertEquals(0, new BigDecimal("30.00").compareTo(saved.getDeposit()));
        assertEquals(diy.getId(), saved.getCategory().getId());
        assertEquals(cassino.getId(), saved.getCity().getId());

        List<ItemPhoto> photos = photosOfDrill();
        assertEquals(1, photos.size(), "still only the old photo");
        try {
            assertArrayEquals(Files.readAllBytes(resource("trapano.jpg")), photos.get(0).getData());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        assertEquals(1, itemPhotos.count(), "no new photo left in the table");
    }

    /** A file of {@code src/test/resources/photos} as a {@link Path}, as in {@link PhotoRulesTest}. */
    private static Path resource(String name) {
        URL url = ListingUpdateH2Test.class.getResource("/photos/" + name);
        if (url == null) {
            throw new IllegalStateException("missing test file: src/test/resources/photos/" + name);
        }
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
