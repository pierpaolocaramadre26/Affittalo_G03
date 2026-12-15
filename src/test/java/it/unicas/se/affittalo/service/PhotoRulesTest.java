package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The rules on the photos of a listing (Taiga task #137, user story #128):
 * the Definition of Done asks for one test per rule.
 *
 * <p>The photos are real files in {@code src/test/resources/photos}, the
 * same kind of files an owner picks in the file chooser:
 * <ul>
 *   <li>{@code trapano.jpg}: a valid JPG, 240 x 160;</li>
 *   <li>{@code bicicletta.png}: a valid PNG, 300 x 200;</li>
 *   <li>{@code lampada.gif}: a real GIF image, a format we do not accept;</li>
 *   <li>{@code non-una-foto.jpg}: a text file renamed to .jpg.</li>
 * </ul>
 * Only the file over 5 MB is not in the repository: it is built in memory
 * and written in a {@link TempDir}, which JUnit deletes at the end.
 *
 * <p>The tests run on H2, through the real service, transaction and
 * Hibernate. As in {@link ListingServiceH2Test} the transaction of the test
 * is switched off ({@code NOT_SUPPORTED}): what the service commits is really
 * in the database, and {@link #cleanUp()} deletes it by hand. So "nothing
 * saved" means really nothing, not "rolled back by the test".
 *
 * <p>The messages are written here as literal strings, not taken from the
 * constants of {@link ListingService}: the test checks the exact words of the
 * acceptance criteria, so a change to the text would make it fail.
 */
@DataJpaTest
@Import({ ListingService.class, AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#137 Regole sulle foto dell'annuncio (storia #128)")
class PhotoRulesTest {

    @Autowired
    private ListingService listings;

    @Autowired
    private AuthService auth;

    @Autowired
    private ItemRepository items;

    @Autowired
    private ItemPhotoRepository itemPhotos;

    @Autowired
    private UserRepository users;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private CityRepository cities;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @TempDir
    Path folder;

    private City cassino;
    private Category diy;

    @BeforeEach
    void setUp() {
        cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        diy = categories.save(new Category("Fai da te"));
        User mario = users.save(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        auth.signIn(mario);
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

    /* ----------------------------------------------------------- formato */

    @Test
    @DisplayName("JPG valido: annuncio pubblicato, foto salvata come image/jpeg")
    void validJpg() throws Exception {
        Item published = listings.publish(request(List.of(resource("trapano.jpg"))));

        List<ItemPhoto> saved = photosOf(published);
        assertEquals(1, saved.size());
        assertEquals(ItemPhoto.JPEG, saved.get(0).getContentType());
        assertArrayEquals(Files.readAllBytes(resource("trapano.jpg")), saved.get(0).getData());
    }

    @Test
    @DisplayName("PNG valido: annuncio pubblicato, foto salvata come image/png")
    void validPng() throws Exception {
        Item published = listings.publish(request(List.of(resource("bicicletta.png"))));

        List<ItemPhoto> saved = photosOf(published);
        assertEquals(1, saved.size());
        assertEquals(ItemPhoto.PNG, saved.get(0).getContentType());
        assertArrayEquals(Files.readAllBytes(resource("bicicletta.png")), saved.get(0).getData());
    }

    @Test
    @DisplayName("formato non ammesso (GIF): «Formato non supportato, usa JPG o PNG», niente salvato")
    void formatNotAllowed() {
        assertRefused(List.of(resource("lampada.gif")), "Formato non supportato, usa JPG o PNG");
    }

    /* -------------------------------------------------------------- peso */

    @Test
    @DisplayName("file oltre 5 MB (creato in memoria): «La foto supera i 5 MB», niente salvato")
    void overFiveMegabytes() throws IOException {
        // A real PNG followed by zeros up to 5 MB + 1 byte: the image would
        // still open, so only the size can be the reason of the refusal.
        byte[] png = Files.readAllBytes(resource("bicicletta.png"));
        byte[] tooBig = Arrays.copyOf(png, 5 * 1024 * 1024 + 1);
        Path big = Files.write(folder.resolve("grande.png"), tooBig);

        assertRefused(List.of(big), "La foto supera i 5 MB");
    }

    /* --------------------------------------------------------- contenuto */

    @Test
    @DisplayName("file non leggibile come immagine (testo rinominato .jpg): «Impossibile leggere la foto»")
    void notAnImage() {
        assertRefused(List.of(resource("non-una-foto.jpg")), "Impossibile leggere la foto");
    }

    /* ------------------------------------------------------------ numero */

    @Test
    @DisplayName("nessuna foto: «Aggiungi almeno una foto», niente salvato")
    void noPhoto() {
        assertRefused(List.of(), "Aggiungi almeno una foto");
    }

    @Test
    @DisplayName("5 foto: accettate tutte e cinque")
    void fivePhotosAccepted() throws Exception {
        List<Path> five = List.of(
                resource("trapano.jpg"),
                resource("bicicletta.png"),
                resource("trapano.jpg"),
                resource("bicicletta.png"),
                resource("trapano.jpg"));

        Item published = listings.publish(request(five));

        assertEquals(5, itemPhotos.countByItemId(published.getId()));
        assertEquals(1, items.count());
    }

    @Test
    @DisplayName("6 foto: «Puoi aggiungere al massimo 5 foto», niente salvato")
    void sixPhotosRefused() {
        List<Path> six = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            six.add(resource("trapano.jpg"));
        }
        assertRefused(six, "Puoi aggiungere al massimo 5 foto");
    }

    /* ----------------------------------------------- ordine e miniatura */

    @Test
    @DisplayName("ordine conservato: la foto in posizione i è l'i-esima scelta, la prima è la copertina")
    void orderKeptFirstIsCover() throws Exception {
        // Not symmetric on purpose: read backwards it would be JPG, JPG, PNG.
        List<Path> chosen = List.of(
                resource("bicicletta.png"),
                resource("trapano.jpg"),
                resource("trapano.jpg"));

        Item published = listings.publish(request(chosen));

        List<ItemPhoto> saved = photosOf(published);
        assertEquals(3, saved.size());
        for (int position = 0; position < chosen.size(); position++) {
            assertEquals(position, saved.get(position).getPosition());
            assertArrayEquals(Files.readAllBytes(chosen.get(position)), saved.get(position).getData(),
                    "the photo in position " + position + " must be the file chosen in that position");
        }
        List<String> types = new ArrayList<>();
        for (ItemPhoto photo : saved) {
            types.add(photo.getContentType());
        }
        assertEquals(List.of(ItemPhoto.PNG, ItemPhoto.JPEG, ItemPhoto.JPEG), types);
        assertTrue(saved.get(0).isCover(), "the first photo chosen is the cover");
        assertFalse(saved.get(1).isCover(), "only one cover");
        assertFalse(saved.get(2).isCover(), "only one cover");
    }

    @Test
    @DisplayName("miniatura larga 480 px, altezza in proporzione (300 x 200 diventa 480 x 320)")
    void thumbnailIs480PixelsWide() throws Exception {
        Item published = listings.publish(request(List.of(resource("bicicletta.png"))));

        BufferedImage thumbnail = TestPhotos.decode(photosOf(published).get(0).getThumbnail());
        assertEquals(480, thumbnail.getWidth());
        assertEquals(320, thumbnail.getHeight());
    }

    /* --------------------------------- errore sulla terza foto: tutto annullato */

    @Test
    @DisplayName("errore sulla terza foto: annullati l'annuncio e le prime due foto")
    void errorOnThirdPhotoCancelsEverything() {
        List<Path> chosen = List.of(
                resource("trapano.jpg"),
                resource("bicicletta.png"),
                resource("non-una-foto.jpg"));

        assertRefused(chosen, "Impossibile leggere la foto");
    }

    /**
     * The same rule when the error comes from the database, after the item
     * and the first two photos have really been written (INSERT sent with
     * flush). The service is built by hand with the real repositories and the
     * real transaction manager; only {@code saveAll} of the photos is
     * replaced: it saves the first two photos for real, then fails on the
     * third, as a database would. Only the rollback can remove what was
     * written.
     */
    @Test
    @DisplayName("errore del database sulla terza foto: annullati anche l'annuncio e le due foto già scritte")
    void databaseErrorOnThirdPhotoRollsBackEverything() {
        ItemPhotoRepository failingOnThird = mock(ItemPhotoRepository.class);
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
        ListingService service = new ListingService(items, failingOnThird, categories, cities, auth,
                transactionManager);
        List<Path> chosen = List.of(
                resource("trapano.jpg"),
                resource("bicicletta.png"),
                resource("trapano.jpg"));

        assertThrows(DatabaseUnavailableException.class, () -> service.publish(request(chosen)));

        assertEquals(0, items.count(), "the item must be rolled back");
        assertEquals(0, itemPhotos.count(), "the first two photos must be rolled back");
    }

    /* ------------------------------------------------------------ helpers */

    /** A valid listing with the given photos. */
    private PublishRequest request(List<Path> chosen) {
        return new PublishRequest("Trapano Bosch", "800 W", diy, cassino, new BigDecimal("8.50"), BigDecimal.ZERO,
                chosen);
    }

    /** The photos of an item read back from the database, in the order of their position. */
    private List<ItemPhoto> photosOf(Item item) {
        return itemPhotos.findByItemIdOrderByPositionAsc(item.getId());
    }

    /** Refused on the photos with the given message, and nothing in the database. */
    private void assertRefused(List<Path> chosen, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> listings.publish(request(chosen)));
        assertEquals(Field.PHOTOS, refused.getField());
        assertEquals(message, refused.getMessage());
        assertEquals(0, items.count(), "no item must be saved");
        assertEquals(0, itemPhotos.count(), "no photo must be saved");
    }

    /**
     * A file of {@code src/test/resources/photos} as a {@link Path}. Maven
     * copies the folder to {@code target/test-classes}, a real folder, so the
     * service reads it as it reads the files of the file chooser.
     */
    private static Path resource(String name) {
        URL url = PhotoRulesTest.class.getResource("/photos/" + name);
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
