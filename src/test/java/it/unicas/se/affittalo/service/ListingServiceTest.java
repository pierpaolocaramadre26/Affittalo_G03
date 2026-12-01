package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
 * Unit tests of the publication rules (Taiga task #68, user story #3).
 *
 * <p>No Spring and no database: only {@link ListingService} is real. The
 * repositories, {@link AuthService} and the transaction manager are Mockito
 * mocks. With a mock transaction manager, {@code TransactionTemplate} still
 * runs the code inside {@code execute}: it only asks the mock to begin and
 * commit, and the mock does nothing.
 *
 * <p>Every rule has its test, and every refusal checks both the exact message
 * of the acceptance criteria and the field the GUI must highlight.
 */
@DisplayName("ListingService: publication rules")
class ListingServiceTest {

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

    /** A complete and valid form; each test changes only the field it is about. */
    private PublishRequest request(String title, BigDecimal price, BigDecimal deposit) {
        return new PublishRequest(title, "Trapano a percussione, 800 W", diy, cassino, price, deposit);
    }

    private PublishRequest valid() {
        return request("Trapano Bosch", new BigDecimal("8.50"), new BigDecimal("30.00"));
    }

    /** Calls publish expecting a refusal, and checks the field and the exact message. */
    private void assertRefused(PublishRequest request, Field field, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> service.publish(request));
        assertEquals(field, refused.getField());
        assertEquals(message, refused.getMessage());
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a valid listing is saved, ACTIVE, with the logged-in user as owner")
    void validListingIsSaved() throws ListingException {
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
        assertEquals(true, published.isActive());
    }

    @Test
    @DisplayName("title and description are trimmed; a blank description becomes null")
    void textsAreTrimmed() throws ListingException {
        Item published = service.publish(new PublishRequest("  Tenda 4 posti  ", "   ", diy, cassino,
                new BigDecimal("12"), BigDecimal.ZERO));

        assertEquals("Tenda 4 posti", published.getTitle());
        assertNull(published.getDescription());
    }

    @Test
    @DisplayName("nobody logged in: «Accedi per pubblicare un annuncio», nothing saved")
    void notLoggedIn() {
        when(auth.currentUser()).thenReturn(Optional.empty());

        NotLoggedInException refused = assertThrows(NotLoggedInException.class, () -> service.publish(valid()));
        assertEquals("Accedi per pubblicare un annuncio", refused.getMessage());
        verify(items, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "title [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    @DisplayName("missing title: «Campo obbligatorio» on the title")
    void missingTitle(String title) {
        assertRefused(request(title, new BigDecimal("8.50"), BigDecimal.ZERO), Field.TITLE, "Campo obbligatorio");
    }

    @Test
    @DisplayName("missing category: «Campo obbligatorio» on the category")
    void missingCategory() {
        assertRefused(new PublishRequest("Trapano", null, null, cassino, BigDecimal.TEN, BigDecimal.ZERO),
                Field.CATEGORY, "Campo obbligatorio");
    }

    @Test
    @DisplayName("missing city: «Campo obbligatorio» on the city")
    void missingCity() {
        assertRefused(new PublishRequest("Trapano", null, diy, null, BigDecimal.TEN, BigDecimal.ZERO),
                Field.CITY, "Campo obbligatorio");
    }

    @Test
    @DisplayName("missing price: «Campo obbligatorio» on the price")
    void missingPrice() {
        assertRefused(request("Trapano", null, BigDecimal.ZERO), Field.PRICE_PER_DAY, "Campo obbligatorio");
    }

    @Test
    @DisplayName("missing deposit: «Campo obbligatorio» on the deposit")
    void missingDeposit() {
        assertRefused(request("Trapano", BigDecimal.TEN, null), Field.DEPOSIT, "Campo obbligatorio");
    }

    @ParameterizedTest(name = "price {0}")
    @ValueSource(strings = { "0", "0.00", "-1", "-0.01" })
    @DisplayName("price 0 or negative: «Il prezzo deve essere maggiore di 0» (criterion 4)")
    void priceNotPositive(String price) {
        assertRefused(request("Trapano", new BigDecimal(price), BigDecimal.ZERO),
                Field.PRICE_PER_DAY, "Il prezzo deve essere maggiore di 0");
    }

    @ParameterizedTest(name = "deposit {0}")
    @ValueSource(strings = { "-1", "-0.01" })
    @DisplayName("negative deposit: «La cauzione non può essere negativa» (criterion 5)")
    void negativeDeposit(String deposit) {
        assertRefused(request("Trapano", BigDecimal.TEN, new BigDecimal(deposit)),
                Field.DEPOSIT, "La cauzione non può essere negativa");
    }

    @Test
    @DisplayName("deposit 0 is accepted; the smallest price, 0.01, too")
    void zeroDepositAccepted() throws ListingException {
        Item published = service.publish(request("Trapano", new BigDecimal("0.01"), BigDecimal.ZERO));

        assertEquals(0, published.getDeposit().signum());
    }

    @Test
    @DisplayName("category that does not exist in the database: refused on the category")
    void unknownCategory() {
        Category ghost = new Category("Fantasma");
        ReflectionTestUtils.setField(ghost, "id", 99L);
        when(categories.findById(99L)).thenReturn(Optional.empty());

        assertRefused(new PublishRequest("Trapano", null, ghost, cassino, BigDecimal.TEN, BigDecimal.ZERO),
                Field.CATEGORY, "Categoria inesistente: scegline una dall'elenco");
    }

    @Test
    @DisplayName("category never saved (no id): refused without asking the database")
    void categoryWithoutId() {
        Category notSaved = new Category("Nuova");

        assertRefused(new PublishRequest("Trapano", null, notSaved, cassino, BigDecimal.TEN, BigDecimal.ZERO),
                Field.CATEGORY, "Categoria inesistente: scegline una dall'elenco");
        verify(categories, never()).findById(any());
    }

    @Test
    @DisplayName("city that does not exist in the database: refused on the city")
    void unknownCity() {
        City ghost = new City("Atlantide", "XX", BigDecimal.ZERO, BigDecimal.ZERO);
        ReflectionTestUtils.setField(ghost, "id", 99L);
        when(cities.findById(99L)).thenReturn(Optional.empty());

        assertRefused(new PublishRequest("Trapano", null, diy, ghost, BigDecimal.TEN, BigDecimal.ZERO),
                Field.CITY, "Città inesistente: scegline una dall'elenco");
    }

    @Test
    @DisplayName("title longer than 100 characters: refused on the title")
    void titleTooLong() {
        assertRefused(request("x".repeat(101), BigDecimal.TEN, BigDecimal.ZERO), Field.TITLE, "Massimo 100 caratteri");
    }

    @Test
    @DisplayName("description longer than 1000 characters: refused on the description")
    void descriptionTooLong() {
        assertRefused(new PublishRequest("Trapano", "x".repeat(1001), diy, cassino, BigDecimal.TEN, BigDecimal.ZERO),
                Field.DESCRIPTION, "Massimo 1000 caratteri");
    }

    @ParameterizedTest(name = "price {0}")
    @ValueSource(strings = { "1000000", "8.505" })
    @DisplayName("price that does not fit DECIMAL(8,2): refused, not a database error")
    void priceDoesNotFit(String price) {
        assertRefused(request("Trapano", new BigDecimal(price), BigDecimal.ZERO),
                Field.PRICE_PER_DAY, "Importo non valido: al massimo 999999,99 euro, con due decimali");
    }

    @Test
    @DisplayName("deposit that does not fit DECIMAL(8,2): refused on the deposit")
    void depositDoesNotFit() {
        assertRefused(request("Trapano", BigDecimal.TEN, new BigDecimal("1000000")),
                Field.DEPOSIT, "Importo non valido: al massimo 999999,99 euro, con due decimali");
    }

    @Test
    @DisplayName("trailing zeros do not count as decimals: 8.500 is accepted")
    void trailingZerosAccepted() throws ListingException {
        Item published = service.publish(request("Trapano", new BigDecimal("8.500"), BigDecimal.ZERO));

        assertEquals(0, new BigDecimal("8.50").compareTo(published.getPricePerDay()));
    }

    @Test
    @DisplayName("database down while saving: «Servizio non disponibile, riprova più tardi»")
    void databaseDownWhileSaving() {
        when(items.saveAndFlush(any(Item.class))).thenThrow(new DataAccessResourceFailureException("down"));

        DatabaseUnavailableException failure = assertThrows(DatabaseUnavailableException.class,
                () -> service.publish(valid()));
        assertEquals("Servizio non disponibile, riprova più tardi", failure.getMessage());
    }

    @Test
    @DisplayName("database down when the transaction starts: the same message")
    void databaseDownAtTransactionStart() {
        PlatformTransactionManager down = mock(PlatformTransactionManager.class);
        when(down.getTransaction(any())).thenThrow(new CannotCreateTransactionException("down"));
        ListingService withDatabaseDown = new ListingService(items, categories, cities, auth, down);

        assertThrows(DatabaseUnavailableException.class, () -> withDatabaseDown.publish(valid()));
        verify(items, never()).saveAndFlush(any());
    }
}
