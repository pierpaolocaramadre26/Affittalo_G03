package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * Unit tests of the publication rules (Taiga tasks #68 and #69, user story #3).
 *
 * <p>No Spring and no database: only {@link ListingService} is real. The
 * repositories, {@link AuthService} and the transaction manager are Mockito
 * mocks. With a mock transaction manager, {@code TransactionTemplate} still
 * runs the code inside {@code execute}: it only asks the mock to begin and
 * commit, and the mock does nothing.
 *
 * <h2>How the tests are grouped</h2>
 * <p>Each {@link Nested} class is one rule, so the report of {@code ./mvnw test}
 * reads like a checklist. The first group, {@link GuideCases}, holds exactly the
 * seven cases listed by task #69 in the Sprint 1 guide, with the same names: the
 * Product Owner can tick them one by one. The other groups add the limits.
 *
 * <p>Every refusal checks three things: the exact message of the acceptance
 * criteria, the field the GUI must highlight, and that nothing was saved.
 *
 * <p>Since task #136 every valid publication carries at least one photo: a
 * real small JPG written in a {@link TempDir} before each test. The rules on
 * the photos themselves are in the group {@link Photos}.
 */
@DisplayName("ListingService: publication rules")
class ListingServiceTest {

    private static final String REQUIRED = "Campo obbligatorio";
    private static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";
    private static final String DEPOSIT_NEGATIVE = "La cauzione non può essere negativa";
    private static final String CATEGORY_NOT_FOUND = "Categoria inesistente: scegline una dall'elenco";
    private static final String CITY_NOT_FOUND = "Città inesistente: scegline una dall'elenco";
    private static final String AMOUNT_NOT_VALID = "Importo non valido: al massimo 999999,99 euro, con due decimali";
    private static final String PHOTO_FORMAT = "Formato non supportato, usa JPG o PNG";
    private static final String PHOTO_TOO_BIG = "La foto supera i 5 MB";
    private static final String PHOTO_UNREADABLE = "Impossibile leggere la foto";
    private static final String PHOTO_REQUIRED = "Aggiungi almeno una foto";
    private static final String TOO_MANY_PHOTOS = "Puoi aggiungere al massimo 5 foto";

    @TempDir
    Path folder;

    private ItemRepository items;
    private ItemPhotoRepository itemPhotos;
    private CategoryRepository categories;
    private CityRepository cities;
    private AuthService auth;
    private ListingService service;

    private User mario;
    private Category diy;
    private City cassino;

    /** One valid JPG: the photo of every publication that is not about photos. */
    private List<Path> photos;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        itemPhotos = mock(ItemPhotoRepository.class);
        categories = mock(CategoryRepository.class);
        cities = mock(CityRepository.class);
        auth = mock(AuthService.class);
        service = new ListingService(items, itemPhotos, categories, cities, auth,
                mock(PlatformTransactionManager.class));
        photos = List.of(TestPhotos.jpg(folder, "trapano.jpg"));

        cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        diy = new Category("Fai da te");
        // The ids are set by the database; here there is none, so we set them by hand.
        ReflectionTestUtils.setField(cassino, "id", 1L);
        ReflectionTestUtils.setField(diy, "id", 2L);
        mario = new User("Mario", "Rossi", "mario@example.com", "hash", cassino);

        // By default Mario is logged in, and category and city exist.
        when(auth.currentUser()).thenReturn(Optional.of(mario));
        when(categories.findById(2L)).thenReturn(Optional.of(diy));
        when(cities.findById(1L)).thenReturn(Optional.of(cassino));
        // saveAndFlush gives back the item it receives, as the real repository does.
        when(items.saveAndFlush(any(Item.class))).thenAnswer(call -> call.getArgument(0));
    }

    // ------------------------------------------------------------------ helpers

    /** A form with the given title, price and deposit; the rest is valid. */
    private PublishRequest request(String title, BigDecimal price, BigDecimal deposit) {
        return new PublishRequest(title, "Trapano a percussione, 800 W", diy, cassino, price, deposit, photos);
    }

    /** A form with the given price and deposit; the rest is valid. */
    private PublishRequest withAmounts(String price, String deposit) {
        return request("Trapano Bosch", amount(price), amount(deposit));
    }

    /** A complete and valid form; each test changes only the field it is about. */
    private PublishRequest valid() {
        return withAmounts("8.50", "30.00");
    }

    /** Calls publish expecting a refusal, and checks the field, the exact message and that nothing was saved. */
    private void assertRefused(PublishRequest request, Field field, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> service.publish(request));
        assertEquals(field, refused.getField());
        assertEquals(message, refused.getMessage());
        verify(items, never()).saveAndFlush(any());
        verify(itemPhotos, never()).saveAll(anyIterable());
    }

    /** A valid form with the given photos. */
    private PublishRequest withPhotos(List<Path> chosen) {
        return new PublishRequest("Trapano Bosch", null, diy, cassino, new BigDecimal("8.50"), BigDecimal.ZERO,
                chosen);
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

    /** A category that the database does not have (any more). */
    private Category unknownCategory() {
        Category ghost = new Category("Fantasma");
        ReflectionTestUtils.setField(ghost, "id", 99L);
        when(categories.findById(99L)).thenReturn(Optional.empty());
        return ghost;
    }

    // --------------------------------------------------------------- the groups

    @Nested
    @DisplayName("Casi della guida #69")
    class GuideCases {

        @Test
        @DisplayName("annuncio valido: salvato, attivo, con l'utente collegato come proprietario")
        void validListing() throws ListingException {
            Item published = service.publish(valid());

            ArgumentCaptor<Item> saved = ArgumentCaptor.forClass(Item.class);
            verify(items).saveAndFlush(saved.capture());
            assertSame(saved.getValue(), published);
            assertEquals("Trapano Bosch", published.getTitle());
            assertSame(mario, published.getOwner());
            assertSame(diy, published.getCategory());
            assertSame(cassino, published.getCity());
            assertEquals(new BigDecimal("8.50"), published.getPricePerDay());
            assertEquals(new BigDecimal("30.00"), published.getDeposit());
            assertTrue(published.isActive());
        }

        @Test
        @DisplayName("prezzo 0: «Il prezzo deve essere maggiore di 0»")
        void zeroPrice() {
            assertRefused(withAmounts("0", "30.00"), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }

        @Test
        @DisplayName("prezzo negativo: «Il prezzo deve essere maggiore di 0»")
        void negativePrice() {
            assertRefused(withAmounts("-5.00", "30.00"), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }

        @Test
        @DisplayName("cauzione negativa: «La cauzione non può essere negativa»")
        void negativeDeposit() {
            assertRefused(withAmounts("8.50", "-10.00"), Field.DEPOSIT, DEPOSIT_NEGATIVE);
        }

        @Test
        @DisplayName("cauzione 0: accettata")
        void zeroDepositAccepted() throws ListingException {
            Item published = service.publish(withAmounts("8.50", "0"));

            assertEquals(0, published.getDeposit().signum());
            verify(items).saveAndFlush(any(Item.class));
        }

        @Test
        @DisplayName("campo obbligatorio vuoto: «Campo obbligatorio» sul campo vuoto")
        void emptyRequiredField() {
            assertRefused(request("", new BigDecimal("8.50"), BigDecimal.ZERO), Field.TITLE, REQUIRED);
        }

        @Test
        @DisplayName("categoria inesistente: rifiutata sulla categoria")
        void unknownCategoryRefused() {
            assertRefused(new PublishRequest("Trapano", null, unknownCategory(), cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos), Field.CATEGORY, CATEGORY_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Utente collegato")
    class LoggedInUser {

        @Test
        @DisplayName("nessuno collegato: «Accedi per pubblicare un annuncio», niente salvato")
        void notLoggedIn() {
            when(auth.currentUser()).thenReturn(Optional.empty());

            NotLoggedInException refused = assertThrows(NotLoggedInException.class, () -> service.publish(valid()));
            assertEquals("Accedi per pubblicare un annuncio", refused.getMessage());
            verify(items, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("il controllo sull'utente viene prima di tutto, anche con il modulo sbagliato")
        void loginIsCheckedFirst() {
            when(auth.currentUser()).thenReturn(Optional.empty());

            assertThrows(NotLoggedInException.class,
                    () -> service.publish(request("", new BigDecimal("-1"), new BigDecimal("-1"))));
        }
    }

    @Nested
    @DisplayName("Campi obbligatori (criterio 3)")
    class RequiredFields {

        @ParameterizedTest(name = "titolo [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = { "   ", "\t" })
        @DisplayName("titolo mancante o di soli spazi")
        void missingTitle(String title) {
            assertRefused(request(title, new BigDecimal("8.50"), BigDecimal.ZERO), Field.TITLE, REQUIRED);
        }

        @Test
        @DisplayName("categoria mancante")
        void missingCategory() {
            assertRefused(new PublishRequest("Trapano", null, null, cassino, BigDecimal.TEN, BigDecimal.ZERO, photos),
                    Field.CATEGORY, REQUIRED);
        }

        @Test
        @DisplayName("città mancante")
        void missingCity() {
            assertRefused(new PublishRequest("Trapano", null, diy, null, BigDecimal.TEN, BigDecimal.ZERO, photos),
                    Field.CITY, REQUIRED);
        }

        @Test
        @DisplayName("prezzo mancante")
        void missingPrice() {
            assertRefused(withAmounts(null, "0"), Field.PRICE_PER_DAY, REQUIRED);
        }

        @Test
        @DisplayName("cauzione mancante")
        void missingDeposit() {
            assertRefused(withAmounts("10", null), Field.DEPOSIT, REQUIRED);
        }

        @Test
        @DisplayName("la descrizione è facoltativa: null è accettato")
        void descriptionIsOptional() throws ListingException {
            Item published = service.publish(new PublishRequest("Trapano", null, diy, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos));

            assertNull(published.getDescription());
        }

        @Test
        @DisplayName("titolo e descrizione senza spazi ai bordi; descrizione vuota diventa null")
        void textsAreTrimmed() throws ListingException {
            Item published = service.publish(new PublishRequest("  Tenda 4 posti  ", "   ", diy, cassino,
                    new BigDecimal("12"), BigDecimal.ZERO, photos));

            assertEquals("Tenda 4 posti", published.getTitle());
            assertNull(published.getDescription());
        }

        @Test
        @DisplayName("modulo assente: rifiutato senza campo")
        void missingForm() {
            assertRefused(null, null, "Dati dell'annuncio mancanti");
        }
    }

    @Nested
    @DisplayName("Prezzo al giorno (criterio 4)")
    class Price {

        @ParameterizedTest(name = "prezzo {0}")
        @ValueSource(strings = { "0", "0.00", "-0.01", "-1", "-999999.99" })
        @DisplayName("zero o negativo: rifiutato")
        void notPositive(String price) {
            assertRefused(withAmounts(price, "0"), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }

        @ParameterizedTest(name = "prezzo {0}")
        @ValueSource(strings = { "0.01", "1", "8.5", "999999.99" })
        @DisplayName("dal minimo (0,01) al massimo della colonna (999999,99): accettato")
        void accepted(String price) throws ListingException {
            Item published = service.publish(withAmounts(price, "0"));

            assertEquals(0, new BigDecimal(price).compareTo(published.getPricePerDay()));
        }

        @ParameterizedTest(name = "prezzo {0}")
        @ValueSource(strings = { "1000000", "8.505" })
        @DisplayName("oltre DECIMAL(8,2): rifiutato come dato sbagliato, non come database spento")
        void doesNotFit(String price) {
            assertRefused(withAmounts(price, "0"), Field.PRICE_PER_DAY, AMOUNT_NOT_VALID);
        }

        @Test
        @DisplayName("gli zeri finali non contano come decimali: 8,500 è accettato")
        void trailingZerosAccepted() throws ListingException {
            Item published = service.publish(withAmounts("8.500", "0"));

            assertEquals(0, new BigDecimal("8.50").compareTo(published.getPricePerDay()));
        }
    }

    @Nested
    @DisplayName("Cauzione (criterio 5)")
    class Deposit {

        @ParameterizedTest(name = "cauzione {0}")
        @ValueSource(strings = { "-0.01", "-1", "-999999.99" })
        @DisplayName("negativa: rifiutata")
        void negative(String deposit) {
            assertRefused(withAmounts("10", deposit), Field.DEPOSIT, DEPOSIT_NEGATIVE);
        }

        @ParameterizedTest(name = "cauzione {0}")
        @ValueSource(strings = { "0", "0.00", "0.01", "999999.99" })
        @DisplayName("da 0 al massimo della colonna: accettata")
        void accepted(String deposit) throws ListingException {
            Item published = service.publish(withAmounts("10", deposit));

            assertEquals(0, new BigDecimal(deposit).compareTo(published.getDeposit()));
        }

        @Test
        @DisplayName("oltre DECIMAL(8,2): rifiutata sulla cauzione")
        void doesNotFit() {
            assertRefused(withAmounts("10", "1000000"), Field.DEPOSIT, AMOUNT_NOT_VALID);
        }
    }

    @Nested
    @DisplayName("Categoria e città esistenti")
    class CategoryAndCity {

        @Test
        @DisplayName("categoria mai salvata (senza id): rifiutata senza interrogare il database")
        void categoryWithoutId() {
            assertRefused(new PublishRequest("Trapano", null, new Category("Nuova"), cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos), Field.CATEGORY, CATEGORY_NOT_FOUND);
            verify(categories, never()).findById(any());
        }

        @Test
        @DisplayName("città che non esiste nel database: rifiutata sulla città")
        void unknownCity() {
            City ghost = new City("Atlantide", "XX", BigDecimal.ZERO, BigDecimal.ZERO);
            ReflectionTestUtils.setField(ghost, "id", 99L);
            when(cities.findById(99L)).thenReturn(Optional.empty());

            assertRefused(new PublishRequest("Trapano", null, diy, ghost, BigDecimal.TEN, BigDecimal.ZERO, photos),
                    Field.CITY, CITY_NOT_FOUND);
        }

        @Test
        @DisplayName("si salva la categoria letta dal database, non quella arrivata dal modulo")
        void savesTheStoredCategory() throws ListingException {
            Category fromTheForm = new Category("Fai da te");
            ReflectionTestUtils.setField(fromTheForm, "id", 2L);

            Item published = service.publish(new PublishRequest("Trapano", null, fromTheForm, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos));

            assertSame(diy, published.getCategory());
        }
    }

    @Nested
    @DisplayName("Lunghezza dei testi")
    class Lengths {

        @Test
        @DisplayName("titolo di 100 caratteri: accettato")
        void titleAtTheLimit() throws ListingException {
            Item published = service.publish(request("x".repeat(100), BigDecimal.TEN, BigDecimal.ZERO));

            assertEquals(100, published.getTitle().length());
        }

        @Test
        @DisplayName("titolo di 101 caratteri: «Massimo 100 caratteri»")
        void titleTooLong() {
            assertRefused(request("x".repeat(101), BigDecimal.TEN, BigDecimal.ZERO), Field.TITLE,
                    "Massimo 100 caratteri");
        }

        @Test
        @DisplayName("descrizione di 1000 caratteri: accettata")
        void descriptionAtTheLimit() throws ListingException {
            Item published = service.publish(new PublishRequest("Trapano", "x".repeat(1000), diy, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos));

            assertEquals(1000, published.getDescription().length());
        }

        @Test
        @DisplayName("descrizione di 1001 caratteri: «Massimo 1000 caratteri»")
        void descriptionTooLong() {
            assertRefused(new PublishRequest("Trapano", "x".repeat(1001), diy, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, photos), Field.DESCRIPTION, "Massimo 1000 caratteri");
        }
    }

    /**
     * When several fields are wrong, the service reports the first one in the
     * order of the form: the GUI highlights that one, the user fixes it, presses
     * «Pubblica» again and sees the next.
     */
    @Nested
    @DisplayName("Più errori insieme: si segnala il primo campo del modulo")
    class ErrorOrder {

        @Test
        @DisplayName("titolo vuoto e prezzo 0: errore sul titolo")
        void titleBeforePrice() {
            assertRefused(request("", BigDecimal.ZERO, BigDecimal.ZERO), Field.TITLE, REQUIRED);
        }

        @Test
        @DisplayName("prezzo 0 e cauzione negativa: errore sul prezzo")
        void priceBeforeDeposit() {
            assertRefused(withAmounts("0", "-1"), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }

        @Test
        @DisplayName("categoria inesistente e prezzo 0: errore sul prezzo, senza interrogare il database")
        void formBeforeDatabase() {
            assertRefused(new PublishRequest("Trapano", null, unknownCategory(), cassino,
                    BigDecimal.ZERO, BigDecimal.ZERO, photos), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
            verify(categories, never()).findById(any());
        }
    }

    /**
     * User story #128, criteria 2, 3, 4, 7 and 8 (Taiga task #136). Each
     * test writes real image files: the service reads them as it reads the
     * files chosen in the form.
     */
    @Nested
    @DisplayName("Foto (storia #128)")
    class Photos {

        @Test
        @DisplayName("una foto: salvata in posizione 0 (copertina), con il suo formato e l'annuncio")
        void onePhoto() throws ListingException {
            Item published = service.publish(withPhotos(photos));

            List<ItemPhoto> saved = savedPhotos();
            assertEquals(1, saved.size());
            ItemPhoto cover = saved.get(0);
            assertSame(published, cover.getItem());
            assertEquals(0, cover.getPosition());
            assertTrue(cover.isCover());
            assertEquals(ItemPhoto.JPEG, cover.getContentType());
        }

        @Test
        @DisplayName("cinque foto: salvate tutte, nell'ordine di scelta (posizione = indice nella lista)")
        void fivePhotos() throws Exception {
            List<Path> five = List.of(
                    TestPhotos.png(folder, "1.png"),
                    TestPhotos.jpg(folder, "2.jpg"),
                    TestPhotos.image(folder, "3.jpeg", "jpg", 200, 200),
                    TestPhotos.png(folder, "4.PNG"),
                    TestPhotos.jpg(folder, "5.JPG"));

            service.publish(withPhotos(five));

            List<ItemPhoto> saved = savedPhotos();
            assertEquals(5, saved.size());
            for (int position = 0; position < 5; position++) {
                assertEquals(position, saved.get(position).getPosition());
                assertArrayEquals(Files.readAllBytes(five.get(position)), saved.get(position).getData(),
                        "photo " + position + " must be the file chosen in that position");
            }
            assertEquals(ItemPhoto.PNG, saved.get(0).getContentType());
            assertEquals(ItemPhoto.JPEG, saved.get(1).getContentType());
        }

        @Test
        @DisplayName("miniatura larga 480 px, altezza in proporzione, stesso formato dell'originale")
        void thumbnail() throws ListingException {
            service.publish(withPhotos(List.of(TestPhotos.image(folder, "largo.png", "png", 2000, 1000))));

            ItemPhoto saved = savedPhotos().get(0);
            BufferedImage thumbnail = TestPhotos.decode(saved.getThumbnail());
            assertEquals(480, thumbnail.getWidth());
            assertEquals(240, thumbnail.getHeight());
            // A PNG starts with the byte 0x89, a JPG with 0xFF.
            assertEquals((byte) 0x89, saved.getThumbnail()[0]);
        }

        @Test
        @DisplayName("la miniatura di un JPG è un JPG leggibile")
        void jpegThumbnail() throws ListingException {
            service.publish(withPhotos(photos));

            ItemPhoto saved = savedPhotos().get(0);
            assertEquals((byte) 0xFF, saved.getThumbnail()[0]);
            assertEquals(ItemPhoto.THUMBNAIL_WIDTH, TestPhotos.decode(saved.getThumbnail()).getWidth());
        }

        // ------------------------------------------------------ criteri 7 e 8

        @Test
        @DisplayName("criterio 7: nessuna foto: «Aggiungi almeno una foto», niente salvato")
        void noPhoto() {
            assertRefused(withPhotos(List.of()), Field.PHOTOS, PHOTO_REQUIRED);
        }

        @Test
        @DisplayName("criterio 7: lista delle foto assente: «Aggiungi almeno una foto»")
        void nullPhotoList() {
            assertRefused(withPhotos(null), Field.PHOTOS, PHOTO_REQUIRED);
        }

        @Test
        @DisplayName("criterio 8: sei foto: «Puoi aggiungere al massimo 5 foto», niente salvato")
        void sixPhotos() {
            List<Path> six = new ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                six.add(TestPhotos.jpg(folder, i + ".jpg"));
            }
            assertRefused(withPhotos(six), Field.PHOTOS, TOO_MANY_PHOTOS);
        }

        @Test
        @DisplayName("criterio 8: il numero si controlla prima di leggere i file")
        void countBeforeFiles() {
            List<Path> six = Arrays.asList(folder.resolve("a.gif"), null, null, null, null, null);
            assertRefused(withPhotos(six), Field.PHOTOS, TOO_MANY_PHOTOS);
        }

        // ---------------------------------------------------------- criterio 2

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = { "gif", "bmp" })
        @DisplayName("criterio 2: immagine GIF o BMP: «Formato non supportato, usa JPG o PNG»")
        void otherImageFormat(String format) {
            Path other = TestPhotos.image(folder, "foto." + format, format, 100, 100);
            assertRefused(withPhotos(List.of(other)), Field.PHOTOS, PHOTO_FORMAT);
        }

        @Test
        @DisplayName("criterio 2: file senza estensione: «Formato non supportato, usa JPG o PNG»")
        void noExtension() {
            Path file = TestPhotos.image(folder, "foto", "jpg", 100, 100);
            assertRefused(withPhotos(List.of(file)), Field.PHOTOS, PHOTO_FORMAT);
        }

        @Test
        @DisplayName("criterio 2: GIF rinominata .png (nome giusto, contenuto no): «Formato non supportato»")
        void gifRenamedToPng() {
            Path disguised = TestPhotos.image(folder, "foto.png", "gif", 100, 100);
            assertRefused(withPhotos(List.of(disguised)), Field.PHOTOS, PHOTO_FORMAT);
        }

        @Test
        @DisplayName("un PNG chiamato .jpg è comunque JPG o PNG: accettato, salvato come PNG")
        void pngNamedJpg() throws ListingException {
            Path file = TestPhotos.image(folder, "foto.jpg", "png", 100, 100);

            service.publish(withPhotos(List.of(file)));

            assertEquals(ItemPhoto.PNG, savedPhotos().get(0).getContentType());
        }

        // ---------------------------------------------------------- criterio 3

        @Test
        @DisplayName("criterio 3: foto di 5 MB + 1 byte: «La foto supera i 5 MB»")
        void tooBig() {
            Path big = TestPhotos.pngOfSize(folder, "grande.png", ItemPhoto.MAX_SIZE_BYTES + 1);
            assertRefused(withPhotos(List.of(big)), Field.PHOTOS, PHOTO_TOO_BIG);
        }

        @Test
        @DisplayName("criterio 3: foto di 5 MB esatti: accettata")
        void exactlyFiveMegabytes() throws ListingException {
            Path limit = TestPhotos.pngOfSize(folder, "limite.png", ItemPhoto.MAX_SIZE_BYTES);

            service.publish(withPhotos(List.of(limit)));

            assertEquals(ItemPhoto.MAX_SIZE_BYTES, savedPhotos().get(0).getData().length);
        }

        @Test
        @DisplayName("criterio 3: il peso si controlla prima del contenuto (file grande e illeggibile)")
        void sizeBeforeContent() {
            Path big = TestPhotos.file(folder, "grande.jpg", new byte[ItemPhoto.MAX_SIZE_BYTES + 1]);
            assertRefused(withPhotos(List.of(big)), Field.PHOTOS, PHOTO_TOO_BIG);
        }

        // ---------------------------------------------------------- criterio 4

        @Test
        @DisplayName("criterio 4: testo rinominato .jpg: «Impossibile leggere la foto»")
        void textRenamedToJpg() {
            Path text = TestPhotos.file(folder, "foto.jpg", "non sono una foto".getBytes(StandardCharsets.UTF_8));
            assertRefused(withPhotos(List.of(text)), Field.PHOTOS, PHOTO_UNREADABLE);
        }

        @Test
        @DisplayName("criterio 4: PNG troncato (solo l'inizio del file): «Impossibile leggere la foto»")
        void truncatedPng() throws Exception {
            byte[] whole = Files.readAllBytes(TestPhotos.png(folder, "intero.png"));
            Path truncated = TestPhotos.file(folder, "troncato.png", Arrays.copyOf(whole, 40));
            assertRefused(withPhotos(List.of(truncated)), Field.PHOTOS, PHOTO_UNREADABLE);
        }

        @Test
        @DisplayName("criterio 4: file vuoto: «Impossibile leggere la foto»")
        void emptyFile() {
            Path empty = TestPhotos.file(folder, "vuoto.png", new byte[0]);
            assertRefused(withPhotos(List.of(empty)), Field.PHOTOS, PHOTO_UNREADABLE);
        }

        @Test
        @DisplayName("criterio 4: file che non esiste più: «Impossibile leggere la foto»")
        void missingFile() {
            assertRefused(withPhotos(List.of(folder.resolve("sparito.jpg"))), Field.PHOTOS, PHOTO_UNREADABLE);
        }

        @Test
        @DisplayName("criterio 4: elemento null nella lista: «Impossibile leggere la foto»")
        void nullPhoto() {
            assertRefused(withPhotos(Arrays.asList((Path) null)), Field.PHOTOS, PHOTO_UNREADABLE);
        }

        // ------------------------------------------------------------ l'ordine

        @Test
        @DisplayName("una foto sbagliata tra foto buone: rifiutato tutto, nessuna foto salvata")
        void oneWrongAmongGood() {
            List<Path> chosen = List.of(
                    TestPhotos.jpg(folder, "buona.jpg"),
                    TestPhotos.image(folder, "cattiva.gif", "gif", 50, 50),
                    TestPhotos.png(folder, "buona.png"));
            assertRefused(withPhotos(chosen), Field.PHOTOS, PHOTO_FORMAT);
        }

        @Test
        @DisplayName("titolo vuoto e nessuna foto: errore sul titolo (prima i campi del modulo)")
        void formFieldsBeforePhotos() {
            assertRefused(new PublishRequest("", null, diy, cassino, BigDecimal.TEN, BigDecimal.ZERO, List.of()),
                    Field.TITLE, REQUIRED);
        }

        @Test
        @DisplayName("categoria inesistente e nessuna foto: errore sulle foto, senza interrogare il database")
        void photosBeforeDatabase() {
            assertRefused(new PublishRequest("Trapano", null, unknownCategory(), cassino,
                    BigDecimal.TEN, BigDecimal.ZERO, List.of()), Field.PHOTOS, PHOTO_REQUIRED);
            verify(categories, never()).findById(any());
        }
    }

    @Nested
    @DisplayName("Database non raggiungibile")
    class DatabaseDown {

        @Test
        @DisplayName("durante il salvataggio: «Servizio non disponibile, riprova più tardi»")
        void whileSaving() {
            when(items.saveAndFlush(any(Item.class))).thenThrow(new DataAccessResourceFailureException("down"));

            DatabaseUnavailableException failure = assertThrows(DatabaseUnavailableException.class,
                    () -> service.publish(valid()));
            assertEquals("Servizio non disponibile, riprova più tardi", failure.getMessage());
        }

        @Test
        @DisplayName("all'apertura della transazione: stesso messaggio, niente salvato")
        void atTransactionStart() {
            PlatformTransactionManager down = mock(PlatformTransactionManager.class);
            when(down.getTransaction(any())).thenThrow(new CannotCreateTransactionException("down"));
            ListingService withDatabaseDown = new ListingService(items, itemPhotos, categories, cities, auth, down);

            assertThrows(DatabaseUnavailableException.class, () -> withDatabaseDown.publish(valid()));
            verify(items, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("durante il salvataggio delle foto: «Servizio non disponibile», nessun «Annuncio pubblicato»")
        void whileSavingPhotos() {
            when(itemPhotos.saveAll(anyIterable())).thenThrow(new DataAccessResourceFailureException("down"));

            DatabaseUnavailableException failure = assertThrows(DatabaseUnavailableException.class,
                    () -> service.publish(valid()));
            assertEquals("Servizio non disponibile, riprova più tardi", failure.getMessage());
        }
    }

    /** The amount written as text, or null if there is no text (the "empty field" case). */
    private static BigDecimal amount(String text) {
        if (text == null) {
            return null;
        }
        return new BigDecimal(text);
    }
}
