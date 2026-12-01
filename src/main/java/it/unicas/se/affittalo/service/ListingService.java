package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

/**
 * Publishes listings (Taiga task #68, user story #3). The guide calls it
 * "AnnuncioService".
 *
 * <p>Steps, in order: somebody must be logged in; the form must be complete
 * and valid; category and city must exist in the database; then the item is
 * saved in a transaction. The method returns only after the commit, so the
 * GUI shows {@link #PUBLISHED} only when the listing is really in the database
 * (criterion 8).
 */
@Service
public class ListingService {

    /** The confirmation the GUI shows after {@link #publish} returns (criterion 8). */
    public static final String PUBLISHED = "Annuncio pubblicato";

    /** The texts the user reads; the two on price and deposit are the exact words of criteria 4 and 5. */
    static final String REQUIRED = "Campo obbligatorio";
    static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";
    static final String DEPOSIT_NEGATIVE = "La cauzione non può essere negativa";
    static final String CATEGORY_NOT_FOUND = "Categoria inesistente: scegline una dall'elenco";
    static final String CITY_NOT_FOUND = "Città inesistente: scegline una dall'elenco";
    static final String TITLE_TOO_LONG = "Massimo " + ListingService.MAX_TITLE_LENGTH + " caratteri";
    static final String DESCRIPTION_TOO_LONG = "Massimo " + ListingService.MAX_DESCRIPTION_LENGTH + " caratteri";
    static final String AMOUNT_NOT_VALID = "Importo non valido: al massimo 999999,99 euro, con due decimali";

    /** The sizes of the columns of {@code items}: a longer value would make the INSERT fail. */
    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;

    /** DECIMAL(8,2): six digits before the comma, two after. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999.99");

    private final ItemRepository items;
    private final CategoryRepository categories;
    private final CityRepository cities;
    private final AuthService auth;
    private final TransactionTemplate transaction;

    /**
     * Constructor injection, as in the other services. The
     * {@link PlatformTransactionManager} is the object that Spring Boot already
     * creates for JPA; the unit tests pass a mock.
     */
    public ListingService(ItemRepository items, CategoryRepository categories, CityRepository cities,
                          AuthService auth, PlatformTransactionManager transactionManager) {
        this.items = items;
        this.categories = categories;
        this.cities = cities;
        this.auth = auth;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Publishes a new listing, owned by the logged-in user.
     *
     * @param request the data of the publish form
     * @return the saved item, with its id, already committed
     * @throws NotLoggedInException         if nobody is logged in
     * @throws InvalidListingDataException  if a field is missing or breaks a rule;
     *                                      {@link InvalidListingDataException#getField()} says which
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public Item publish(PublishRequest request) throws NotLoggedInException, InvalidListingDataException {
        User owner = auth.currentUser().orElseThrow(NotLoggedInException::new);
        if (request == null) {
            throw new InvalidListingDataException(null, "Dati dell'annuncio mancanti");
        }

        // 1. Checks that need no database, in the order of the form.
        String title = required(request.title(), Field.TITLE);
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new InvalidListingDataException(Field.TITLE, TITLE_TOO_LONG);
        }
        if (request.category() == null) {
            throw new InvalidListingDataException(Field.CATEGORY, REQUIRED);
        }
        if (request.city() == null) {
            throw new InvalidListingDataException(Field.CITY, REQUIRED);
        }
        BigDecimal pricePerDay = request.pricePerDay();
        if (pricePerDay == null) {
            throw new InvalidListingDataException(Field.PRICE_PER_DAY, REQUIRED);
        }
        if (!Item.isValidPricePerDay(pricePerDay)) {
            throw new InvalidListingDataException(Field.PRICE_PER_DAY, PRICE_NOT_POSITIVE);
        }
        checkAmountFits(pricePerDay, Field.PRICE_PER_DAY);
        BigDecimal deposit = request.deposit();
        if (deposit == null) {
            throw new InvalidListingDataException(Field.DEPOSIT, REQUIRED);
        }
        if (!Item.isValidDeposit(deposit)) {
            throw new InvalidListingDataException(Field.DEPOSIT, DEPOSIT_NEGATIVE);
        }
        checkAmountFits(deposit, Field.DEPOSIT);
        String description = request.description();
        if (description != null && description.trim().length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidListingDataException(Field.DESCRIPTION, DESCRIPTION_TOO_LONG);
        }

        // 2. Checks on the database and save, in one transaction.
        try {
            return transaction.execute(status -> {
                Category category = findCategory(request.category());
                City city = findCity(request.city());
                Item item = new Item(title, description, pricePerDay, deposit, owner, category, city);
                // saveAndFlush sends the INSERT now, inside the try: a failure
                // surfaces here, not later.
                return items.saveAndFlush(item);
            });
            // Here the transaction is committed: only now is the listing published.
        } catch (Refused refused) {
            // A category or city that does not exist: TransactionTemplate has
            // already rolled back (nothing had been written anyway).
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /** The category as stored in the database, or a refusal if it does not exist (any more). */
    private Category findCategory(Category picked) {
        Optional<Category> found = picked.getId() == null ? Optional.empty() : categories.findById(picked.getId());
        return found.orElseThrow(() -> new Refused(Field.CATEGORY, CATEGORY_NOT_FOUND));
    }

    /** The city as stored in the database, or a refusal if it does not exist. */
    private City findCity(City picked) {
        Optional<City> found = picked.getId() == null ? Optional.empty() : cities.findById(picked.getId());
        return found.orElseThrow(() -> new Refused(Field.CITY, CITY_NOT_FOUND));
    }

    /**
     * The column is DECIMAL(8,2): more than two decimals or more than
     * 999999.99 would make the INSERT fail, and the user would read «Servizio
     * non disponibile» for a typing mistake. {@code stripTrailingZeros} makes
     * "12.500" count as two decimals.
     */
    private static void checkAmountFits(BigDecimal amount, Field field) throws InvalidListingDataException {
        if (amount.compareTo(MAX_AMOUNT) > 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new InvalidListingDataException(field, AMOUNT_NOT_VALID);
        }
    }

    /** Returns the trimmed value, or fails if it is null or blank. */
    private static String required(String value, Field field) throws InvalidListingDataException {
        if (value == null || value.isBlank()) {
            throw new InvalidListingDataException(field, REQUIRED);
        }
        return value.trim();
    }

    /**
     * Carries a refusal out of the transaction.
     *
     * <p>The code inside {@code transaction.execute(...)} is a lambda that may
     * not throw checked exceptions, so the checked
     * {@link InvalidListingDataException} travels wrapped in this unchecked one.
     * A RuntimeException also tells TransactionTemplate to roll back.
     */
    private static final class Refused extends RuntimeException {
        private final InvalidListingDataException reason;

        Refused(Field field, String message) {
            super(message, null, false, false);
            this.reason = new InvalidListingDataException(field, message);
        }
    }
}
