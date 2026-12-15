package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.ItemThumbnail;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Publication on a real H2 database (Taiga tasks #68 and #69, criterion 8).
 *
 * <p>{@code @DataJpaTest} normally runs every test in a transaction that is
 * rolled back at the end. Here it is switched off with
 * {@code Propagation.NOT_SUPPORTED}: the transaction of {@link ListingService}
 * must really commit, otherwise we could not prove that the listing is in the
 * database when {@code publish} returns. So {@link #cleanUp()} deletes the rows
 * by hand.
 *
 * <p>Since task #136 every publication carries photos, real JPG and PNG files
 * written in a {@link TempDir}: the tests at the end check that the item and
 * its photos are committed together, or not at all (criterion 11 of user
 * story #128).
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Publication on H2")
class ListingServiceH2Test {

    @Autowired
    private ListingService listings;

    @Autowired
    private AuthService auth;

    @Autowired
    private ItemRepository items;

    @Autowired
    private ItemPhotoRepository itemPhotos;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @TempDir
    Path folder;

    /** One valid JPG, enough for every publication that is not about photos. */
    private List<Path> photos;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    private City cassino;
    private Category diy;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        User mario = users.save(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        auth.signIn(mario);
        photos = List.of(TestPhotos.jpg(folder, "trapano.jpg"));
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign keys.
        itemPhotos.deleteAll();
        items.deleteAll();
        users.deleteAll();
        categories.deleteAll();
        cities.deleteAll();
    }

    @Test
    @DisplayName("publish commits: the listing is read back with owner, category and city")
    void publishedListingIsInTheDatabase() throws ListingException {
        Item published = listings.publish(new PublishRequest("Trapano Bosch", "800 W", diy, cassino,
                new BigDecimal("8.50"), BigDecimal.ZERO, photos));

        assertNotNull(published.getId());
        // A new read from the database, with the query used by the list screen.
        Item reread = items.findByOwnerIdOrderByPublishedAtDesc(published.getOwner().getId()).get(0);
        assertEquals("Trapano Bosch", reread.getTitle());
        assertEquals("Mario", reread.getOwner().getFirstName());
        assertEquals("Fai da te", reread.getCategory().getName());
        assertEquals("Cassino", reread.getCity().getName());
        assertEquals(0, new BigDecimal("8.50").compareTo(reread.getPricePerDay()));
        assertEquals(0, reread.getDeposit().signum());
    }

    @Test
    @DisplayName("a category that does not exist is refused and nothing is saved")
    void unknownCategoryLeavesNothing() {
        Category deleted = new Category("Cancellata");
        ReflectionTestUtils.setField(deleted, "id", 9999L);

        assertThrows(InvalidListingDataException.class, () -> listings.publish(
                new PublishRequest("Trapano", null, deleted, cassino, BigDecimal.TEN, BigDecimal.ZERO, photos)));
        assertEquals(0, items.count());
    }

    /*
     * Task #69 on the real database: the cases of the guide go through the
     * service, the transaction and Hibernate, not through mocks.
     */

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            prezzo 0                 | Trapano | 0     | 30  | PRICE_PER_DAY | Il prezzo deve essere maggiore di 0
            prezzo negativo          | Trapano | -5    | 30  | PRICE_PER_DAY | Il prezzo deve essere maggiore di 0
            cauzione negativa        | Trapano | 8.50  | -10 | DEPOSIT       | La cauzione non può essere negativa
            campo obbligatorio vuoto | ''      | 8.50  | 30  | TITLE         | Campo obbligatorio
            """)
    @DisplayName("#69 su H2: ogni dato sbagliato è rifiutato con il suo messaggio e la tabella resta vuota")
    void guideCaseRefused(String guideCase, String title, String price, String deposit,
                          Field field, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> listings.publish(new PublishRequest(title, null, diy, cassino,
                        new BigDecimal(price), new BigDecimal(deposit), photos)));

        assertEquals(field, refused.getField());
        assertEquals(message, refused.getMessage());
        assertEquals(0, items.count());
    }

    @Test
    @DisplayName("#69 su H2: cauzione 0 accettata e salvata come 0")
    void zeroDepositIsStored() throws ListingException {
        Item published = listings.publish(new PublishRequest("Tenda", null, diy, cassino,
                new BigDecimal("12.00"), BigDecimal.ZERO, photos));

        Item reread = items.findById(published.getId()).orElseThrow();
        assertEquals(0, reread.getDeposit().signum());
        assertEquals(1, items.count());
    }

    /* ------------------------------------------------------------------
     * Task #136: the photos on the real database (story #128).
     * ------------------------------------------------------------------ */

    @Test
    @DisplayName("#136: annuncio con una foto pubblicato; la copertina è nell'elenco con la sua miniatura")
    void publishWithOnePhoto() throws ListingException {
        Item published = listings.publish(request(photos));

        assertEquals(1, itemPhotos.countByItemId(published.getId()));
        ItemPhoto cover = itemPhotos.findByItemIdOrderByPositionAsc(published.getId()).get(0);
        assertTrue(cover.isCover());
        assertEquals(ItemPhoto.JPEG, cover.getContentType());
        List<ItemThumbnail> thumbnails = itemPhotos.findCoverThumbnailsByItemIds(List.of(published.getId()));
        assertEquals(1, thumbnails.size());
        assertEquals(ItemPhoto.THUMBNAIL_WIDTH, TestPhotos.decode(thumbnails.get(0).thumbnail()).getWidth());
    }

    @Test
    @DisplayName("#136: annuncio con cinque foto pubblicato; rilette nell'ordine di scelta")
    void publishWithFivePhotos() throws ListingException {
        List<Path> five = List.of(
                TestPhotos.png(folder, "1.png"),
                TestPhotos.jpg(folder, "2.jpg"),
                TestPhotos.png(folder, "3.png"),
                TestPhotos.jpg(folder, "4.jpeg"),
                TestPhotos.png(folder, "5.png"));

        Item published = listings.publish(request(five));

        List<ItemPhoto> reread = itemPhotos.findByItemIdOrderByPositionAsc(published.getId());
        assertEquals(5, reread.size());
        List<String> types = new ArrayList<>();
        for (ItemPhoto photo : reread) {
            types.add(photo.getContentType());
        }
        assertEquals(List.of(ItemPhoto.PNG, ItemPhoto.JPEG, ItemPhoto.PNG, ItemPhoto.JPEG, ItemPhoto.PNG), types);
        for (int position = 0; position < 5; position++) {
            assertEquals(position, reread.get(position).getPosition());
        }
    }

    @Test
    @DisplayName("#136 criterio 7: nessuna foto: rifiutato, né annuncio né foto nel database")
    void noPhotoLeavesNothing() {
        assertRefusedOnPhotos(List.of(), "Aggiungi almeno una foto");
    }

    @Test
    @DisplayName("#136 criterio 8: sei foto: rifiutato, né annuncio né foto nel database")
    void sixPhotosLeaveNothing() {
        List<Path> six = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            six.add(TestPhotos.jpg(folder, i + ".jpg"));
        }
        assertRefusedOnPhotos(six, "Puoi aggiungere al massimo 5 foto");
    }

    @Test
    @DisplayName("#136 criterio 2: quarta foto in formato GIF: rifiutato, nemmeno le prime tre sono salvate")
    void wrongFormatLeavesNothing() {
        List<Path> chosen = List.of(
                TestPhotos.jpg(folder, "1.jpg"),
                TestPhotos.jpg(folder, "2.jpg"),
                TestPhotos.png(folder, "3.png"),
                TestPhotos.image(folder, "4.gif", "gif", 50, 50));
        assertRefusedOnPhotos(chosen, "Formato non supportato, usa JPG o PNG");
    }

    /**
     * Criterion 11: the database refuses the photos after the item has been
     * written. Here the service is built by hand with the real item
     * repository and the real transaction manager, but a photo repository
     * that fails as a database would: the INSERT of the item has already been
     * sent (saveAndFlush), so only the rollback can remove it.
     */
    @Test
    @DisplayName("#136 criterio 11: il salvataggio delle foto fallisce: anche l'annuncio è annullato")
    void failingPhotoRollsBackTheItem() {
        ItemPhotoRepository failing = mock(ItemPhotoRepository.class);
        when(failing.saveAll(anyIterable())).thenThrow(new DataIntegrityViolationException("photo refused"));
        ListingService withFailingPhotos = new ListingService(items, failing, categories, cities, auth,
                transactionManager);

        assertThrows(DatabaseUnavailableException.class,
                () -> withFailingPhotos.publish(request(List.of(TestPhotos.png(folder, "foto.png")))));

        assertEquals(0, items.count());
        assertEquals(0, itemPhotos.count());
    }

    /** A valid listing with the given photos. */
    private PublishRequest request(List<Path> chosen) {
        return new PublishRequest("Trapano Bosch", "800 W", diy, cassino, new BigDecimal("8.50"), BigDecimal.ZERO,
                chosen);
    }

    private void assertRefusedOnPhotos(List<Path> chosen, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> listings.publish(request(chosen)));
        assertEquals(Field.PHOTOS, refused.getField());
        assertEquals(message, refused.getMessage());
        assertEquals(0, items.count());
        assertEquals(0, itemPhotos.count());
    }
}
