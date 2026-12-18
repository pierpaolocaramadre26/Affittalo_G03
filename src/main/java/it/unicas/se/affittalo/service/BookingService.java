package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import it.unicas.se.affittalo.error.BookingException;
import it.unicas.se.affittalo.error.BookingException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ItemRepository;

@Service
public class BookingService {

    public static final String REQUEST_SENT = "Richiesta inviata";
    public static final String REQUEST_ACCEPTED = "Richiesta accettata";
    public static final String REQUEST_REJECTED = "Richiesta rifiutata";

    public static final Set<BookingStatus> BLOCKING_STATUSES = Collections.unmodifiableSet(
            EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS));

    static final String NOT_LOGGED_IN = "Accedi per prenotare";
    static final String REQUIRED = "Campo obbligatorio";
    static final String END_BEFORE_START = "La data di fine non può precedere la data di inizio";
    static final String START_IN_PAST = "Il noleggio non può iniziare nel passato";
    static final String OWN_ITEM = "Non puoi prenotare un tuo oggetto";
    static final String ITEM_NOT_ACTIVE = "Questo annuncio non è più disponibile";
    static final String NOT_AVAILABLE = "L'oggetto non è disponibile in queste date";
    static final String ALREADY_BOOKED = "Date già prenotate";
    //Messaggio quando lo stesso utente rimanda una richiesta con le stesse date per lo stesso oggetto
    static final String ALREADY_REQUESTED = "Hai già inviato una richiesta per queste date";
    static final String ALREADY_STARTED = "Non puoi accettare un noleggio che doveva già iniziare";
    static final String NOT_LOGGED_IN_OWNER = "Accedi per gestire le richieste ricevute";
    static final String NOT_YOUR_REQUEST = "Puoi gestire solo le richieste dei tuoi annunci";
    static final String NOT_PENDING = "Questa richiesta non è più in attesa";
    static final String TOTAL_TOO_HIGH = "Periodo troppo lungo: il totale supera 999999,99 euro";

    /** Criterion 3 of user story #154: the agreed price is 0 or less. */
    public static final String PRICE_NOT_POSITIVE = "Il prezzo deve essere maggiore di 0";

    /** Criterion 4 of user story #154: the agreed price is higher than the price of the request. */
    public static final String PRICE_ABOVE_REQUEST = "Il prezzo concordato non può superare quello della richiesta";

    /**
     * Criterion 5 of user story #154: the amount is badly written. The window
     * shows it when the text is not a number; the service uses it for an
     * empty price or for more than two decimals, which a number can still have.
     */
    public static final String AMOUNT_NOT_VALID = "Inserisci un importo in euro, per esempio 12,50";

    /** Criterion 7 of user story #164: only the renter of a booking can pay it. */
    static final String NOT_YOUR_BOOKING = "Puoi pagare solo i tuoi noleggi";

    /**
     * Criterion 8 of user story #155: shown by the screens after
     * {@link #confirmEnd}, only once the confirmation is saved.
     */
    public static final String END_CONFIRMED = "Conferma registrata";

    /** Criterion 7 of user story #155: only the owner and the renter can confirm the end. */
    public static final String NOT_YOUR_RENTAL = "Puoi confermare solo i tuoi noleggi";

    /**
     * Criterion 11 of user story #155: the end of a rental not paid yet
     * cannot be confirmed. Public because the screens show it next to the
     * two disabled buttons.
     */
    public static final String NOT_PAID = "Il noleggio non è stato ancora pagato";

    /**
     * Criterion 9 of user story #155: a CONFIRMED booking is concluded by
     * itself when more than this many days have passed since its end date.
     */
    public static final int AUTO_COMPLETE_DAYS = 14;

    private static final BigDecimal MAX_TOTAL = new BigDecimal("999999.99");

    private final BookingRepository bookings;
    private final ItemRepository items;
    private final AvailabilityRepository availabilities;
    private final AuthService auth;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    public BookingService(BookingRepository bookings, ItemRepository items, AvailabilityRepository availabilities,
                          AuthService auth, PlatformTransactionManager transactionManager) {
        this(bookings, items, availabilities, auth, transactionManager, Clock.systemDefaultZone());
    }

    BookingService(BookingRepository bookings, ItemRepository items, AvailabilityRepository availabilities,
                   AuthService auth, PlatformTransactionManager transactionManager, Clock clock) {
        this.bookings = bookings;
        this.items = items;
        this.availabilities = availabilities;
        this.auth = auth;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public static long days(LocalDate startDate, LocalDate endDate) {
        return ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    public static BigDecimal rentalTotal(BigDecimal pricePerDay, LocalDate startDate, LocalDate endDate) {
        return pricePerDay.multiply(BigDecimal.valueOf(days(startDate, endDate)));
    }

    public BookingSummary summary(Item item, LocalDate startDate, LocalDate endDate) throws BookingException {
        currentRenter(item);
        checkRequest(item, startDate, endDate);
        try {
            return transaction.execute(status -> {
                Item current = checkBookable(item, startDate, endDate);
                return summaryOf(current, startDate, endDate);
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public Booking request(Item item, LocalDate startDate, LocalDate endDate) throws BookingException {
        User renter = currentRenter(item);
        checkRequest(item, startDate, endDate);
        try {
            return transaction.execute(status -> {
                Item current = checkBookable(item, startDate, endDate);
                //Se l'utente ha già una richiesta in attesa con le stesse date per questo oggetto, la nuova viene rifiutata.
                //Con date diverse invece la richiesta passa normalmente
                boolean alreadyRequested = bookings.existsByItemIdAndRenterIdAndStartDateAndEndDateAndStatus(
                        current.getId(), renter.getId(), startDate, endDate, BookingStatus.PENDING);
                if (alreadyRequested) {
                    throw new Refused(null, ALREADY_REQUESTED);
                }
                return bookings.saveAndFlush(new Booking(current, renter, startDate, endDate));
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    static BookingSummary summaryOf(Item item, LocalDate startDate, LocalDate endDate) {
        BigDecimal rental = rentalTotal(item.getPricePerDay(), startDate, endDate);
        return new BookingSummary(item, startDate, endDate, days(startDate, endDate), item.getPricePerDay(),
                rental, item.getDeposit(), rental.add(item.getDeposit()));
    }

    private User currentRenter(Item item) throws BookingException {
        User renter = auth.currentUser().orElse(null);
        if (renter == null) {
            throw new BookingException(null, NOT_LOGGED_IN);
        }
        if (item == null || item.getId() == null) {
            throw new BookingException(null, ITEM_NOT_ACTIVE);
        }
        if (isOwner(renter, item)) {
            throw new BookingException(null, OWN_ITEM);
        }
        return renter;
    }

    private void checkRequest(Item item, LocalDate startDate, LocalDate endDate) throws BookingException {
        checkPeriod(startDate, endDate, LocalDate.now(clock));
        if (rentalTotal(item.getPricePerDay(), startDate, endDate).compareTo(MAX_TOTAL) > 0) {
            throw new BookingException(Field.END_DATE, TOTAL_TOO_HIGH);
        }
    }

    private Item checkBookable(Item item, LocalDate startDate, LocalDate endDate) {
        // The listing as it is now in the database: gone or not active means refused.
        Item current = items.findById(item.getId()).orElse(null);
        if (current == null || !current.isActive()) {
            throw new Refused(null, ITEM_NOT_ACTIVE);
        }
        List<Availability> periods = availabilities.findByItemIdOrderByStartDateAsc(current.getId());
        if (!AvailabilityService.covers(periods, startDate, endDate)) {
            throw new Refused(null, NOT_AVAILABLE);
        }
        if (bookings.existsOverlapping(current.getId(), startDate, endDate, BLOCKING_STATUSES)) {
            throw new Refused(null, ALREADY_BOOKED);
        }
        return current;
    }

    /**
     * True if the logged-in user can pay this booking now (criterion 1 of
     * user story #164): it is CONFIRMED («Confermata»), not paid yet, and
     * the logged-in user is its renter. The «Paga» button is enabled only
     * when this returns true.
     *
     * <p>It reads only the booking in memory, with no query to the database,
     * because the screen calls it once for every row of the table.
     */
    public boolean canPay(Booking booking) {
        return booking != null
                && booking.getStatus() == BookingStatus.CONFIRMED
                && !booking.isPaid()
                && isRenter(auth.currentUser(), booking);
    }

    /**
     * True if the logged-in user can still accept or reject this request
     * (task #176, user story #151, criterion 2): it is PENDING («In attesa»)
     * and the logged-in user owns the item. «Accetta» and «Rifiuta» are
     * enabled only when this returns true. Like {@link #canPay} it reads only
     * the booking in memory: {@link #accept} and {@link #reject} check again
     * against the database.
     */
    public boolean canAnswer(Booking booking) {
        Optional<User> user = auth.currentUser();
        return booking != null
                && booking.getStatus() == BookingStatus.PENDING
                && user.isPresent()
                && isOwner(user.get(), booking.getItem());
    }

    /**
     * True if the logged-in user can confirm the end of this rental now
     * (task #203, criteria 1, 2, 5 and 11 of user story #155). The buttons
     * «Oggetto restituito» and «Noleggio senza problemi» are enabled only
     * when this returns true, that is when:
     * <ul>
     *   <li>the booking is CONFIRMED («Confermata») and paid;</li>
     *   <li>the rental has started: its start date is today or earlier;</li>
     *   <li>the logged-in user is the owner of the item and has not
     *       confirmed yet, or is the renter and has not confirmed yet
     *       (criterion 5: after the confirmation the button is disabled).</li>
     * </ul>
     *
     * <p>Like {@link #canPay} it reads only the booking in memory, with no
     * query, because the screen calls it for the selected row:
     * {@link #confirmEnd} checks everything again against the database.
     */
    public boolean canConfirmEnd(Booking booking) {
        if (booking == null) {
            return false;
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            return false;
        }
        // Criterion 11: a rental not paid yet cannot be concluded.
        if (!booking.isPaid()) {
            return false;
        }
        // A rental that starts after today has not even begun.
        if (booking.getStartDate().isAfter(LocalDate.now(clock))) {
            return false;
        }
        Optional<User> user = auth.currentUser();
        if (user.isEmpty()) {
            return false;
        }
        // The owner can confirm only once, and so can the renter.
        if (isOwner(user.get(), booking.getItem())) {
            return !booking.isOwnerConfirmedEnd();
        }
        if (isRenter(user, booking)) {
            return !booking.isRenterConfirmedEnd();
        }
        // Somebody else's rental.
        return false;
    }

    /**
     * Confirms the end of a rental for the logged-in user (task #203, user
     * story #155): «Oggetto restituito» if they are the owner of the item,
     * «Noleggio senza problemi» if they are the renter.
     *
     * <p>The steps, in the same transaction as {@link #pay} and {@link #accept}:
     * <ol>
     *   <li>the booking is read again from the database with findById, so
     *       the checks use its current state and not the copy on the screen
     *       (the other side may have confirmed in the meantime);</li>
     *   <li>the logged-in user must be its owner or its renter, otherwise
     *       «Puoi confermare solo i tuoi noleggi» (criterion 7);</li>
     *   <li>it must be paid, otherwise «Il noleggio non è stato ancora
     *       pagato» (criterion 11);</li>
     *   <li>{@link Booking#confirmEndByOwner} or
     *       {@link Booking#confirmEndByRenter} records the confirmation: with
     *       both confirmations the booking becomes COMPLETED and, being paid,
     *       gets the date in depositReturnedAt (criteria 5, 6 and 12);</li>
     *   <li>saveAndFlush writes the change. If the save fails the transaction
     *       is rolled back and DatabaseUnavailableException is thrown: nothing
     *       changes, and the screen does not show «Conferma registrata»
     *       (criterion 8).</li>
     * </ol>
     *
     * @return the booking as saved
     * @throws BookingException with «Puoi confermare solo i tuoi noleggi» or
     *         «Il noleggio non è stato ancora pagato»
     * @throws IllegalStateException if the booking is not CONFIRMED, has not
     *         started yet, or this side has already confirmed
     */
    public Booking confirmEnd(Booking booking) throws BookingException {
        Optional<User> user = auth.currentUser();
        if (user.isEmpty() || booking == null || booking.getId() == null) {
            throw new BookingException(null, NOT_YOUR_RENTAL);
        }
        LocalDate today = LocalDate.now(clock);
        try {
            return transaction.execute(status -> {
                Booking current = bookings.findById(booking.getId()).orElse(null);
                if (current == null) {
                    throw new Refused(null, NOT_YOUR_RENTAL);
                }
                // Who is confirming? Decided on the booking just read from the database.
                boolean owner = isOwner(user.get(), current.getItem());
                boolean renter = isRenter(user, current);
                if (!owner && !renter) {
                    throw new Refused(null, NOT_YOUR_RENTAL);
                }
                if (!current.isPaid()) {
                    throw new Refused(null, NOT_PAID);
                }
                if (owner) {
                    current.confirmEndByOwner(today);
                } else {
                    current.confirmEndByRenter(today);
                }
                return bookings.saveAndFlush(current);
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Concludes by itself every rental left without one or both confirmations
     * (task #203, criteria 9 and 10 of user story #155): a CONFIRMED booking
     * whose end date plus {@value #AUTO_COMPLETE_DAYS} days comes before
     * today becomes COMPLETED («Conclusa»). If it was paid,
     * {@link Booking#complete()} also sets depositReturnedAt (criterion 12).
     *
     * <p>«More than 14 days» means: with today = 20 December, a rental ended
     * on 5 December (15 days before) is concluded, one ended on 6 December
     * (exactly 14 days before) is not yet. In the query this is
     * {@code endDate < today - 14}, the same as {@code endDate + 14 < today}.
     *
     * <p>There is no timer: the method is called when the app starts
     * ({@link OverdueRentalsRunner}) and every time «Richieste inviate» or
     * «Richieste ricevute» is opened ({@link #myBookings},
     * {@link #receivedRequests}). A booking that should have been concluded
     * while the app was closed is concluded at the next of these moments.
     *
     * @param today the current day; the tests pass a fixed one
     * @return how many bookings were concluded
     * @throws DatabaseUnavailableException if the database cannot be reached
     */
    public int completeOverdue(LocalDate today) {
        LocalDate lastEndToKeep = today.minusDays(AUTO_COMPLETE_DAYS);
        try {
            Integer completed = transaction.execute(status -> {
                List<Booking> overdue = bookings.findByStatusAndEndDateBefore(BookingStatus.CONFIRMED,
                        lastEndToKeep);
                for (Booking booking : overdue) {
                    booking.complete();
                }
                bookings.saveAll(overdue);
                bookings.flush();
                return overdue.size();
            });
            // A TransactionTemplate may return null; here it means nothing was done.
            if (completed == null) {
                return 0;
            }
            return completed;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Simulated payment of a confirmed booking (task #193, user story #164).
     *
     * <p>The steps:
     * <ol>
     *   <li>only the renter of the booking can pay it, otherwise
     *       «Puoi pagare solo i tuoi noleggi» (criterion 7);</li>
     *   <li>inside one transaction the booking is read again from the
     *       database, so the check uses its current state and not the copy
     *       shown on the screen, then {@link Booking#pay()} saves the date
     *       of the payment, and the change is written with saveAndFlush;</li>
     *   <li>if the database cannot be reached or the save fails, the
     *       transaction is rolled back and DatabaseUnavailableException is
     *       thrown: the booking stays unpaid, both in the database and in
     *       the object passed by the screen, which is never changed here
     *       (criterion 4).</li>
     * </ol>
     *
     * <p>The transaction is the same TransactionTemplate used by
     * {@link #request}: it works as {@code @Transactional}, but also lets the
     * method turn a failed commit into DatabaseUnavailableException.
     *
     * @return the booking as saved, with its payment date
     * @throws BookingException with «Puoi pagare solo i tuoi noleggi» if the
     *         logged-in user is not the renter, or nobody is logged in
     * @throws IllegalStateException if the booking is not CONFIRMED or is already paid
     */
    public Booking pay(Booking booking) throws BookingException {
        if (booking == null || booking.getId() == null || !isRenter(auth.currentUser(), booking)) {
            throw new BookingException(null, NOT_YOUR_BOOKING);
        }
        try {
            return transaction.execute(status -> {
                Booking current = bookings.findById(booking.getId()).orElse(null);
                if (current == null) {
                    throw new Refused(null, NOT_YOUR_BOOKING);
                }
                current.pay();
                return bookings.saveAndFlush(current);
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public List<Booking> myBookings() {
        Optional<User> renter = auth.currentUser();
        if (renter.isEmpty() || renter.get().getId() == null) {
            return List.of();
        }
        // Criterion 10 of user story #155: opening «Richieste inviate»
        // concludes the rentals left without confirmations (task #203).
        completeOverdue(LocalDate.now(clock));
        try {
            return bookings.findByRenterIdOrderByRequestedAtDesc(renter.get().getId());
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public List<Booking> receivedRequests() {
        Optional<User> owner = auth.currentUser();
        if (owner.isEmpty() || owner.get().getId() == null) {
            return List.of();
        }
        // Criterion 10 of user story #155: opening «Richieste ricevute»
        // concludes the rentals left without confirmations (task #203).
        completeOverdue(LocalDate.now(clock));
        try {
            return bookings.findByItemOwnerIdOrderByRequestedAtDesc(owner.get().getId());
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Accepts the request at the price per day of the request itself, with
     * no discount: the same as {@code accept(booking, booking.getPricePerDay())}.
     */
    public Booking accept(Booking booking) throws BookingException {
        // A null booking is refused by the other accept, with the same message as before task #200.
        BigDecimal requestedPrice = null;
        if (booking != null) {
            requestedPrice = booking.getPricePerDay();
        }
        return accept(booking, requestedPrice);
    }

    /**
     * The owner accepts a request with an agreed price per day (task #200,
     * user story #154, criteria 3, 4, 6, 7 and 9).
     *
     * <p>The steps:
     * <ol>
     *   <li>someone must be logged in, as for every answer to a request;</li>
     *   <li>the agreed price is checked before the transaction is opened,
     *       with the messages of the criteria: 0 or less is «Il prezzo deve
     *       essere maggiore di 0» (criterion 3), higher than the price of
     *       the request is «Il prezzo concordato non può superare quello
     *       della richiesta» (criterion 4). Nothing is read from the
     *       database for a price that is wrong anyway;</li>
     *   <li>inside the transaction, the same checks as before task #200:
     *       the request is read again, it must be a pending request of one
     *       of the owner's listings, not already started, not overlapping a
     *       confirmed booking; the other pending requests on the same days
     *       are rejected;</li>
     *   <li>{@link Booking#confirm(BigDecimal)} changes price, total and
     *       status together (criterion 7); the deposit stays as it was
     *       (criterion 6);</li>
     *   <li>if the save fails the transaction is rolled back and the request
     *       stays as it was, both in the database and in the object passed
     *       by the screen, which is never changed here (criterion 9).</li>
     * </ol>
     *
     * @return the booking as saved, CONFIRMED, with the agreed price and the new total
     */
    public Booking accept(Booking booking, BigDecimal agreedPricePerDay) throws BookingException {
        User owner = currentOwner(booking);
        checkAgreedPrice(booking, agreedPricePerDay);
        try {
            return transaction.execute(status -> {
                Booking current = pendingRequestOf(owner, booking);
                if (current.getStartDate().isBefore(LocalDate.now(clock))) {
                    throw new Refused(null, ALREADY_STARTED);
                }
                Long itemId = current.getItem().getId();
                if (bookings.existsOverlapping(itemId, current.getStartDate(), current.getEndDate(),
                        BLOCKING_STATUSES)) {
                    throw new Refused(null, ALREADY_BOOKED);
                }
                // Checked again on the booking just read: same result, unless
                // the screen passed a booking whose price is not the saved one.
                if (agreedPricePerDay.compareTo(current.getPricePerDay()) > 0) {
                    throw new Refused(null, PRICE_ABOVE_REQUEST);
                }
                current.confirm(agreedPricePerDay);
                List<Booking> others = bookings.findPendingOverlapping(itemId, current.getStartDate(),
                        current.getEndDate(), current.getId());
                for (Booking other : others) {
                    other.reject();
                }
                bookings.saveAll(others);
                Booking saved = bookings.save(current);
                bookings.flush();
                return saved;
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The summary of the «Accetta» window with the agreed price (task #200,
     * criterion 2 of user story #154): days, agreed price per day, rental
     * total, deposit and total to pay. The window calls it while the owner
     * types, so the computation stays here and not in the controller.
     *
     * <p>Nothing is read or saved: it uses only the booking in memory. The
     * deposit is the one of the booking, which does not change (criterion 6).
     *
     * @throws BookingException with the message of criterion 3, 4 or 5 if the
     *         agreed price is not valid: the window shows it under the field
     */
    public BookingSummary acceptSummary(Booking booking, BigDecimal agreedPricePerDay) throws BookingException {
        if (booking == null) {
            throw new BookingException(null, NOT_PENDING);
        }
        checkAgreedPrice(booking, agreedPricePerDay);
        BigDecimal rental = rentalTotal(agreedPricePerDay, booking.getStartDate(), booking.getEndDate());
        return new BookingSummary(booking.getItem(), booking.getStartDate(), booking.getEndDate(),
                booking.getDays(), agreedPricePerDay, rental, booking.getDeposit(),
                rental.add(booking.getDeposit()));
    }

    /**
     * The messages of criteria 3, 4 and 5 of user story #154, in this order.
     * The final word is {@link Booking#isValidAgreedPrice}: if this method
     * lets a price through, the entity accepts it too.
     */
    private static void checkAgreedPrice(Booking booking, BigDecimal agreedPricePerDay) throws BookingException {
        // An empty field: the amount is missing, so it is badly written.
        if (agreedPricePerDay == null) {
            throw new BookingException(null, AMOUNT_NOT_VALID);
        }
        // Criterion 3: 0 or less.
        if (agreedPricePerDay.signum() <= 0) {
            throw new BookingException(null, PRICE_NOT_POSITIVE);
        }
        // Criterion 4: the owner can lower the price, not raise it.
        if (agreedPricePerDay.compareTo(booking.getPricePerDay()) > 0) {
            throw new BookingException(null, PRICE_ABOVE_REQUEST);
        }
        // Criterion 5: more than two decimals, which DECIMAL(8,2) cannot keep.
        if (!Booking.isValidAgreedPrice(agreedPricePerDay, booking.getPricePerDay())) {
            throw new BookingException(null, AMOUNT_NOT_VALID);
        }
    }

    public Booking reject(Booking booking) throws BookingException {
        User owner = currentOwner(booking);
        try {
            return transaction.execute(status -> {
                Booking current = pendingRequestOf(owner, booking);
                current.reject();
                return bookings.saveAndFlush(current);
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    private User currentOwner(Booking booking) throws BookingException {
        User owner = auth.currentUser().orElse(null);
        if (owner == null) {
            throw new BookingException(null, NOT_LOGGED_IN_OWNER);
        }
        if (booking == null || booking.getId() == null) {
            throw new BookingException(null, NOT_PENDING);
        }
        return owner;
    }

    private Booking pendingRequestOf(User owner, Booking booking) {
        Booking current = bookings.findById(booking.getId()).orElse(null);
        if (current == null) {
            throw new Refused(null, NOT_PENDING);
        }
        if (!isOwner(owner, current.getItem())) {
            throw new Refused(null, NOT_YOUR_REQUEST);
        }
        if (current.getStatus() != BookingStatus.PENDING) {
            throw new Refused(null, NOT_PENDING);
        }
        return current;
    }

    public List<Booking> bookedPeriods(Item item) {
        if (item == null || item.getId() == null) {
            return List.of();
        }
        try {
            return bookings.findByItemIdAndStatusInOrderByStartDateAsc(item.getId(), BLOCKING_STATUSES);
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /** True if the logged-in user (if any) is the renter of the booking. Compared by id, as in isOwner. */
    private static boolean isRenter(Optional<User> user, Booking booking) {
        // Nobody logged in: cannot be the renter.
        if (user.isEmpty()) {
            return false;
        }
        User logged = user.get();
        // A user or a renter without an id cannot be compared.
        if (logged.getId() == null || booking.getRenter() == null) {
            return false;
        }
        // Compared by id, not by object.
        return logged.getId().equals(booking.getRenter().getId());
    }

    private static boolean isOwner(User user, Item item) {
        return user.getId() != null && item.getOwner() != null
                && user.getId().equals(item.getOwner().getId());
    }

    private static void checkPeriod(LocalDate startDate, LocalDate endDate, LocalDate today)
            throws BookingException {
        if (startDate == null) {
            throw new BookingException(Field.START_DATE, REQUIRED);
        }
        if (endDate == null) {
            throw new BookingException(Field.END_DATE, REQUIRED);
        }
        if (startDate.isBefore(today)) {
            throw new BookingException(Field.START_DATE, START_IN_PAST);
        }
        if (endDate.isBefore(startDate)) {
            throw new BookingException(Field.END_DATE, END_BEFORE_START);
        }
    }

    private static final class Refused extends RuntimeException {
        private final BookingException reason;

        Refused(Field field, String message) {
            super(message, null, false, false);
            this.reason = new BookingException(field, message);
        }
    }
}
