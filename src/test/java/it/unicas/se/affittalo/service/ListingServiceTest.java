package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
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
 */
@DisplayName("ListingService: publication rules")
class ListingServiceTest {

    private static final String REQUIRED = "Campo obbligatorio";
    private static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";
    private static final String DEPOSIT_NEGATIVE = "La cauzione non può essere negativa";
    private static final String CATEGORY_NOT_FOUND = "Categoria inesistente: scegline una dall'elenco";
    private static final String CITY_NOT_FOUND = "Città inesistente: scegline una dall'elenco";
    private static final String AMOUNT_NOT_VALID = "Importo non valido: al massimo 999999,99 euro, con due decimali";

    private ItemRepository items;
    private CategoryRepository categories;
    private CityRepository cities;
    private AuthService auth;
    private ListingService service;

    private User mario;
    private Category diy;
    private City cassino;

    @BeforeEach
    void setUp() {
        items = mock(ItemRepository.class);
        categories = mock(CategoryRepository.class);
        cities = mock(CityRepository.class);
        auth = mock(AuthService.class);
        service = new ListingService(items, categories, cities, auth, mock(PlatformTransactionManager.class));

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
        return new PublishRequest(title, "Trapano a percussione, 800 W", diy, cassino, price, deposit);
    }

    /** A form with the given price and deposit; the rest is valid. */
    private PublishRequest withAmounts(String price, String deposit) {
        return request("Trapano Bosch", price == null ? null : new BigDecimal(price),
                deposit == null ? null : new BigDecimal(deposit));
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
                    BigDecimal.TEN, BigDecimal.ZERO), Field.CATEGORY, CATEGORY_NOT_FOUND);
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
            assertRefused(new PublishRequest("Trapano", null, null, cassino, BigDecimal.TEN, BigDecimal.ZERO),
                    Field.CATEGORY, REQUIRED);
        }

        @Test
        @DisplayName("città mancante")
        void missingCity() {
            assertRefused(new PublishRequest("Trapano", null, diy, null, BigDecimal.TEN, BigDecimal.ZERO),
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
                    BigDecimal.TEN, BigDecimal.ZERO));

            assertNull(published.getDescription());
        }

        @Test
        @DisplayName("titolo e descrizione senza spazi ai bordi; descrizione vuota diventa null")
        void textsAreTrimmed() throws ListingException {
            Item published = service.publish(new PublishRequest("  Tenda 4 posti  ", "   ", diy, cassino,
                    new BigDecimal("12"), BigDecimal.ZERO));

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
                    BigDecimal.TEN, BigDecimal.ZERO), Field.CATEGORY, CATEGORY_NOT_FOUND);
            verify(categories, never()).findById(any());
        }

        @Test
        @DisplayName("città che non esiste nel database: rifiutata sulla città")
        void unknownCity() {
            City ghost = new City("Atlantide", "XX", BigDecimal.ZERO, BigDecimal.ZERO);
            ReflectionTestUtils.setField(ghost, "id", 99L);
            when(cities.findById(99L)).thenReturn(Optional.empty());

            assertRefused(new PublishRequest("Trapano", null, diy, ghost, BigDecimal.TEN, BigDecimal.ZERO),
                    Field.CITY, CITY_NOT_FOUND);
        }

        @Test
        @DisplayName("si salva la categoria letta dal database, non quella arrivata dal modulo")
        void savesTheStoredCategory() throws ListingException {
            Category fromTheForm = new Category("Fai da te");
            ReflectionTestUtils.setField(fromTheForm, "id", 2L);

            Item published = service.publish(new PublishRequest("Trapano", null, fromTheForm, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO));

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
                    BigDecimal.TEN, BigDecimal.ZERO));

            assertEquals(1000, published.getDescription().length());
        }

        @Test
        @DisplayName("descrizione di 1001 caratteri: «Massimo 1000 caratteri»")
        void descriptionTooLong() {
            assertRefused(new PublishRequest("Trapano", "x".repeat(1001), diy, cassino,
                    BigDecimal.TEN, BigDecimal.ZERO), Field.DESCRIPTION, "Massimo 1000 caratteri");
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
                    BigDecimal.ZERO, BigDecimal.ZERO), Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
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
            ListingService withDatabaseDown = new ListingService(items, categories, cities, auth, down);

            assertThrows(DatabaseUnavailableException.class, () -> withDatabaseDown.publish(valid()));
            verify(items, never()).saveAndFlush(any());
        }
    }
}
