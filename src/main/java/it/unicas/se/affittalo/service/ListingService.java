package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.InvalidListingDataException.Field;
import it.unicas.se.affittalo.error.ListingException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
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
import it.unicas.se.affittalo.service.PhotoFiles.CheckedPhoto;

/**
 * Publishes listings (Taiga task #68, user story #3). The guide calls it
 * "AnnuncioService".
 *
 * <p>Steps, in order: somebody must be logged in; the form must be complete
 * and valid; the photos must be from 1 to 5 valid JPG or PNG files (task
 * #136, user story #128); category and city must exist in the database; then
 * the item and its photos are saved in one transaction. The method returns
 * only after the commit, so the GUI shows {@link #PUBLISHED} only when the
 * listing and all its photos are really in the database (criterion 8 of story
 * #3, criterion 11 of story #128).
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

    /** The photos (user story #128): the exact words of criteria 2, 3, 4, 7 and 8. */
    static final String PHOTO_FORMAT_NOT_SUPPORTED = "Formato non supportato, usa JPG o PNG";
    static final String PHOTO_TOO_BIG = "La foto supera i 5 MB";
    static final String PHOTO_UNREADABLE = "Impossibile leggere la foto";
    static final String PHOTO_REQUIRED = "Aggiungi almeno una foto";
    public static final String TOO_MANY_PHOTOS = "Puoi aggiungere al massimo " + ItemPhoto.MAX_PHOTOS_PER_ITEM + " foto";

    /** The deletion of a listing (task #180, user story #159): the exact words of the criteria. */
    public static final String NOT_YOUR_LISTING = "Puoi eliminare solo i tuoi annunci";
    public static final String CONFIRMED_RENTALS = "Non puoi eliminare un annuncio con noleggi confermati";

    /**
     * The confirmation the GUI shows after {@link #delete} returns (task #182,
     * user story #159): only then is the deletion in the database.
     */
    public static final String DELETED = "Annuncio eliminato";

    /**
     * Who may see every listing (task #211, user story #161): «Amministrazione»
     * is shown only to administrators, so this message means the check was
     * reached by another path.
     */
    public static final String ADMINISTRATORS_ONLY = "Solo un amministratore può vedere tutti gli annunci";

    /** The edit of a listing (task #177, user story #158): the exact words of criterion 8. */
    public static final String NOT_YOUR_LISTING_TO_EDIT = "Puoi modificare solo i tuoi annunci";

    /**
     * The confirmation the GUI shows after {@link #update} returns (user story
     * #158, criterion 7): only then are the changes in the database.
     */
    public static final String CHANGES_SAVED = "Modifiche salvate";

    /**
     * The booking statuses that stop the deletion: a rental confirmed and not
     * yet concluded («Confermata» or «In corso»). The other statuses do not:
     * the PENDING requests are rejected, and REJECTED, CANCELLED and
     * COMPLETED bookings are already closed.
     */
    static final Set<BookingStatus> STATUSES_BLOCKING_DELETION = Collections.unmodifiableSet(
            EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS));

    /** The sizes of the columns of {@code items}: a longer value would make the INSERT fail. */
    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;

    /** DECIMAL(8,2): six digits before the comma, two after. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999.99");

    private final ItemRepository items;
    private final ItemPhotoRepository photos;
    private final CategoryRepository categories;
    private final CityRepository cities;
    private final BookingRepository bookings;
    private final AuthService auth;
    private final TransactionTemplate transaction;

    /** Gives "today" to the deletion by an administrator; the tests pass a fixed one. */
    private final Clock clock;

    /**
     * Constructor injection, as in the other services. The
     * {@link PlatformTransactionManager} is the object that Spring Boot already
     * creates for JPA; the unit tests pass a mock.
     */
    @Autowired
    public ListingService(ItemRepository items, ItemPhotoRepository photos, CategoryRepository categories,
                          CityRepository cities, BookingRepository bookings, AuthService auth,
                          PlatformTransactionManager transactionManager) {
        this(items, photos, categories, cities, bookings, auth, transactionManager, Clock.systemDefaultZone());
    }

    /** As the constructor above, with the clock that says which rentals have not started yet (task #211). */
    public ListingService(ItemRepository items, ItemPhotoRepository photos, CategoryRepository categories,
                          CityRepository cities, BookingRepository bookings, AuthService auth,
                          PlatformTransactionManager transactionManager, Clock clock) {
        this.items = items;
        this.photos = photos;
        this.categories = categories;
        this.cities = cities;
        this.bookings = bookings;
        this.auth = auth;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * The constructor used before the deletion of listings (task #180),
     * kept for the code that only publishes and reads listings: without the
     * bookings, {@link #delete} cannot be called.
     */
    public ListingService(ItemRepository items, ItemPhotoRepository photos, CategoryRepository categories,
                          CityRepository cities, AuthService auth, PlatformTransactionManager transactionManager) {
        this(items, photos, categories, cities, null, auth, transactionManager);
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
        User owner = auth.currentUser().orElse(null);
        if (owner == null) {
            throw new NotLoggedInException();
        }

        // 1. and 2. The form and the photos, before touching the database.
        CheckedForm form = checkForm(request);

        // 3. Checks on the database and save, in one transaction: the item
        //    and all its photos, or nothing (criterion 11 of story #128).
        try {
            return transaction.execute(status -> {
                Category category = findCategory(request.category());
                City city = findCity(request.city());
                Item item = new Item(form.title(), form.description(), form.pricePerDay(), form.deposit(),
                        owner, category, city);
                // saveAndFlush sends the INSERT now, inside the try: a failure
                // surfaces here, not later.
                Item saved = items.saveAndFlush(item);
                savePhotos(saved, form.photos());
                return saved;
            });
            // Here the transaction is committed: only now is the listing published.
        } catch (Refused refused) {
            // A category or city that does not exist: TransactionTemplate has
            // already rolled back (nothing had been written anyway).
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            // Also a photo that the database refuses ends here: the exception
            // left the lambda, so TransactionTemplate rolled back the item too.
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Changes the data and the photos of a listing of the logged-in user
     * (task #177, user story #158).
     *
     * <p>The form is the same as the publication, so the rules are the same
     * and so are the messages: the method uses {@link #checkForm}, as
     * {@link #publish} does. The steps:
     * <ol>
     *   <li>only the owner can edit the listing, otherwise «Puoi modificare
     *       solo i tuoi annunci». As in {@link #delete}, nobody logged in gets
     *       the same refusal: the edit is reached from «I miei annunci», shown
     *       only to a logged-in user. This check comes first, so a stranger
     *       does not even learn which field of his form is wrong;</li>
     *   <li>the form and the photos are checked as in {@link #publish}, before
     *       the transaction;</li>
     *   <li>inside one transaction the item is read again from the database
     *       (owner checked again on the current data, a deleted listing can no
     *       longer be edited), category and city must exist,
     *       {@link Item#update} changes the fields, and the old photos are
     *       replaced by the new ones.</li>
     * </ol>
     *
     * <h2>All or nothing</h2>
     * <p>The new photos replace <em>all</em> the old ones: the list in the
     * request is the whole new list, in order, the first one is the cover. To
     * keep a photo, the GUI passes it again. If anything fails (a wrong field,
     * a wrong photo, a category deleted in the meantime, the database refusing
     * a row) the exception leaves the lambda, TransactionTemplate rolls back,
     * and the listing keeps its old data and its old photos.
     *
     * <p>The bookings are not touched: each one has its own copy of price
     * and deposit, so the requests already made keep the amounts they had.
     * Status and publication date do not change either.
     *
     * @param item    the listing to edit, as shown on the screen
     * @param request the new data of the form, photos included
     * @return the item as saved, already committed: the GUI can show {@link #CHANGES_SAVED}
     * @throws ListingException             with {@link #NOT_YOUR_LISTING_TO_EDIT} if the user is
     *                                      not the owner, or an {@link InvalidListingDataException}
     *                                      with the same message and field as {@link #publish}
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public Item update(Item item, PublishRequest request) throws ListingException {
        // 1. Only the owner: first on the copy shown on the screen, without the database.
        User owner = auth.currentUser().orElse(null);
        if (owner == null) {
            throw new ListingException(NOT_YOUR_LISTING_TO_EDIT);
        }
        if (item == null || item.getId() == null || !isOwner(owner, item)) {
            throw new ListingException(NOT_YOUR_LISTING_TO_EDIT);
        }

        // 2. The form and the photos: the same checks and messages as publish.
        CheckedForm form = checkForm(request);

        // 3. Read again, change and save, in one transaction.
        try {
            return transaction.execute(status -> {
                // The listing as it is now in the database: gone or deleted means refused.
                Item current = items.findById(item.getId()).orElse(null);
                if (current == null || current.isDeleted()) {
                    throw new NotAllowed(NOT_YOUR_LISTING_TO_EDIT);
                }
                if (!isOwner(owner, current)) {
                    throw new NotAllowed(NOT_YOUR_LISTING_TO_EDIT);
                }
                Category category = findCategory(request.category());
                City city = findCity(request.city());
                current.update(form.title(), form.description(), form.pricePerDay(), form.deposit(),
                        category, city);
                Item saved = items.saveAndFlush(current);
                // The old photos go away with one DELETE, then the new ones
                // take positions 0, 1, ... again: the UNIQUE (item_id, position)
                // allows it because the DELETE is sent first.
                photos.deleteByItemId(saved.getId());
                savePhotos(saved, form.photos());
                return saved;
            });
            // Here the transaction is committed: only now is the listing changed.
        } catch (Refused refused) {
            throw refused.reason;
        } catch (NotAllowed refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            // Also a photo that the database refuses: the item is rolled back
            // to its old data, and the old photos are back.
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The checks of the form that need no database, shared by {@link #publish}
     * and {@link #update}: first the fields, in the order of the form, then
     * the photos.
     *
     * @return the cleaned values (title trimmed) and the photos already read
     */
    private static CheckedForm checkForm(PublishRequest request) throws InvalidListingDataException {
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

        // 2. The photos: first how many, then each file. Reading the files
        //    and making the thumbnails happen here, before the transaction:
        //    the connection to the database is not held while Java decodes
        //    up to 25 MB of images.
        List<CheckedPhoto> checkedPhotos = checkPhotos(request.photos());
        return new CheckedForm(title, description, pricePerDay, deposit, checkedPhotos);
    }

    /** The values of the form after {@link #checkForm}: ready to be saved. */
    private record CheckedForm(String title, String description, BigDecimal pricePerDay, BigDecimal deposit,
                               List<CheckedPhoto> photos) {
    }

    /**
     * Criteria 7 and 8 of story #128, then 2, 3 and 4 on each file, in the
     * order chosen by the owner: the first wrong file stops the publication.
     * The number is checked before reading anything, so six photos of 5 MB
     * are refused without loading 30 MB.
     *
     * @return the checked photos, in the same order (index = position)
     */
    private static List<CheckedPhoto> checkPhotos(List<Path> files) throws InvalidListingDataException {
        // No list at all counts as zero photos.
        int count = 0;
        if (files != null) {
            count = files.size();
        }
        if (count < ItemPhoto.MIN_PHOTOS_PER_ITEM) {
            throw new InvalidListingDataException(Field.PHOTOS, PHOTO_REQUIRED);
        }
        if (count > ItemPhoto.MAX_PHOTOS_PER_ITEM) {
            throw new InvalidListingDataException(Field.PHOTOS, TOO_MANY_PHOTOS);
        }
        List<CheckedPhoto> checked = new ArrayList<>(count);
        for (Path file : files) {
            checked.add(PhotoFiles.check(file));
        }
        return checked;
    }

    /**
     * Saves the photos of the item just saved, inside its transaction. The
     * position is the index in the list: 0, the first photo chosen, is the
     * cover. {@code flush} sends the INSERTs now, so a refusal of the database
     * surfaces inside the transaction and undoes the item as well.
     */
    private void savePhotos(Item item, List<CheckedPhoto> checkedPhotos) {
        List<ItemPhoto> rows = new ArrayList<>(checkedPhotos.size());
        for (int position = 0; position < checkedPhotos.size(); position++) {
            CheckedPhoto photo = checkedPhotos.get(position);
            rows.add(new ItemPhoto(item, position, photo.contentType(), photo.data(), photo.thumbnail()));
        }
        photos.saveAll(rows);
        photos.flush();
    }

    /** The category as stored in the database, or a refusal if it does not exist (any more). */
    private Category findCategory(Category picked) {
        // A category without an id cannot be in the database.
        Category found = null;
        if (picked.getId() != null) {
            found = categories.findById(picked.getId()).orElse(null);
        }
        if (found == null) {
            throw new Refused(Field.CATEGORY, CATEGORY_NOT_FOUND);
        }
        return found;
    }

    /** The city as stored in the database, or a refusal if it does not exist. */
    private City findCity(City picked) {
        // A city without an id cannot be in the database.
        City found = null;
        if (picked.getId() != null) {
            found = cities.findById(picked.getId()).orElse(null);
        }
        if (found == null) {
            throw new Refused(Field.CITY, CITY_NOT_FOUND);
        }
        return found;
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

    /** The original photos of an item, in order (the cover first); empty for an item not saved. */
    public List<byte[]> photosOf(Item item) {
        if (item == null || item.getId() == null) {
            return List.of();
        }
        try {
            return transaction.execute(status -> {
                // Only the bytes of each photo, in the order of their position.
                List<byte[]> originals = new ArrayList<>();
                for (ItemPhoto photo : photos.findByItemIdOrderByPositionAsc(item.getId())) {
                    originals.add(photo.getData());
                }
                return originals;
            });
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public List<Item> activeListingsOf(User owner) {
        if (owner == null || owner.getId() == null) {
            return List.of();
        }
        try {
            return items.findByOwnerIdAndStatusOrderByPublishedAtDesc(owner.getId(), ItemStatus.ACTIVE);
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The listings of the logged-in user for the tab «I miei annunci» of «Il mio
     * profilo» (task #170, user story #156, criterion 4): every item the user
     * published that is not deleted, the most recent first.
     *
     * <p>Unlike {@link #activeListingsOf}, which shows the ACTIVE items of any
     * owner to anybody, here the owner is always the logged-in user, and the
     * suspended items are listed too: they still belong to the user.
     *
     * @return the items of the logged-in user not in {@link ItemStatus#DELETED};
     *         an empty list if nothing has been published yet (criterion 6)
     * @throws NotLoggedInException         if nobody is logged in
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public List<Item> myListings() throws NotLoggedInException {
        // 1. Whose listings? Only the logged-in user's: nobody can ask for
        //    somebody else's id, because the method takes no parameter.
        User owner = auth.currentUser().orElse(null);
        if (owner == null) {
            throw new NotLoggedInException();
        }

        // 2. One query: the filter on the status and the order are done by the
        //    database, not here.
        try {
            return items.findByOwnerIdAndStatusNotOrderByPublishedAtDesc(owner.getId(), ItemStatus.DELETED);
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Every listing of the platform for «Amministrazione» (task #211, user
     * story #161, criterion 4): the items of all the owners that are not
     * deleted, the most recent first, and on the same date the highest id
     * first, as in the list of listings. Suspended items are included too:
     * the administrator must be able to remove them as well.
     *
     * @return the items not in {@link ItemStatus#DELETED}; empty if there are none
     * @throws ListingException             with {@link #ADMINISTRATORS_ONLY} if nobody is
     *                                      logged in or the user is not an administrator
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public List<Item> allListings() throws ListingException {
        User user = auth.currentUser().orElse(null);
        if (user == null || !user.isAdministrator()) {
            throw new ListingException(ADMINISTRATORS_ONLY);
        }
        try {
            return items.findByStatusNotOrderByPublishedAtDescIdDesc(ItemStatus.DELETED);
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Deletes a listing of the logged-in user (task #180, user story #159).
     *
     * <p>The steps:
     * <ol>
     *   <li>inside one transaction the item is read again from the database,
     *       so the checks use its current state and not the copy shown on the
     *       screen;</li>
     *   <li>only its owner can delete it, otherwise «Puoi eliminare solo i
     *       tuoi annunci». The tab «I miei annunci» is shown only to a
     *       logged-in user, so nobody logged in is not a separate case: as in
     *       {@code BookingService.pay}, it gets the same refusal;</li>
     *   <li>with a booking CONFIRMED or IN_PROGRESS (not yet COMPLETED) the
     *       deletion is refused: «Non puoi eliminare un annuncio con noleggi
     *       confermati»;</li>
     *   <li>{@link Item#delete()} puts the item in DELETED, so it disappears
     *       from the list, the search, «I miei annunci» and the public
     *       profile, which all ask for other statuses; and every PENDING
     *       request of the item is rejected. Item and requests are saved in
     *       the same transaction: all or nothing.</li>
     * </ol>
     * <p>No row is removed: the bookings stay in the database, so the renters
     * still see their requests in «Richieste inviate».
     *
     * <h2>An administrator (task #211, user story #161, criteria 7 and 8)</h2>
     * <p>An administrator can delete any listing, so steps 2 and 3 are
     * skipped: neither the owner nor the confirmed rentals stop him. The
     * requests are not rejected but cancelled, because the owner did not
     * decide anything: the PENDING requests and the CONFIRMED rentals that
     * start after today go to CANCELLED («Annullata»). A rental already
     * started, IN_PROGRESS or concluded is left as it is: it really took
     * place. Everything is still saved in the same transaction.
     *
     * @param item the listing to delete
     * @return the item as saved, in {@link ItemStatus#DELETED}
     * @throws ListingException             with {@link #NOT_YOUR_LISTING} or {@link #CONFIRMED_RENTALS}
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public Item delete(Item item) throws ListingException {
        User owner = auth.currentUser().orElse(null);
        if (owner == null) {
            throw new ListingException(NOT_YOUR_LISTING);
        }
        if (item == null || item.getId() == null) {
            throw new ListingException(NOT_YOUR_LISTING);
        }
        boolean administrator = owner.isAdministrator();
        LocalDate today = LocalDate.now(clock);
        try {
            return transaction.execute(status -> {
                // The listing as it is now in the database: gone or deleted means refused.
                Item current = items.findById(item.getId()).orElse(null);
                if (current == null || current.isDeleted()) {
                    throw new NotAllowed(NOT_YOUR_LISTING);
                }
                if (!administrator) {
                    if (!isOwner(owner, current)) {
                        throw new NotAllowed(NOT_YOUR_LISTING);
                    }
                    if (bookings.existsByItemIdAndStatusIn(current.getId(), STATUSES_BLOCKING_DELETION)) {
                        throw new NotAllowed(CONFIRMED_RENTALS);
                    }
                }
                current.delete();
                List<Booking> changed = new ArrayList<>();
                List<Booking> pending = bookings.findByItemIdAndStatus(current.getId(), BookingStatus.PENDING);
                for (Booking booking : pending) {
                    if (administrator) {
                        booking.cancel();
                    } else {
                        booking.reject();
                    }
                    changed.add(booking);
                }
                if (administrator) {
                    // Only the rentals that start after today: from today on the item may already be out.
                    List<Booking> notStarted = bookings.findByItemIdAndStatusAndStartDateAfter(
                            current.getId(), BookingStatus.CONFIRMED, today);
                    for (Booking booking : notStarted) {
                        booking.cancel();
                        changed.add(booking);
                    }
                }
                bookings.saveAll(changed);
                Item saved = items.save(current);
                // flush sends the UPDATEs now, inside the try: a failure
                // surfaces here and rolls back both the item and the requests.
                items.flush();
                return saved;
            });
            // Here the transaction is committed: only now is the listing deleted.
        } catch (NotAllowed refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /** True if the user is the owner of the item. Compared by id, as in BookingService. */
    private static boolean isOwner(User user, Item item) {
        return user.getId() != null && item.getOwner() != null
                && user.getId().equals(item.getOwner().getId());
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

    /**
     * Carries a refused deletion or edit out of the transaction, as
     * {@link Refused} does for the publication: the lambda may not throw the
     * checked {@link ListingException}, and a RuntimeException rolls back.
     */
    private static final class NotAllowed extends RuntimeException {
        private final ListingException reason;

        NotAllowed(String message) {
            super(message, null, false, false);
            this.reason = new ListingException(message);
        }
    }
}
