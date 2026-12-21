package it.unicas.se.affittalo.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.ItemPhoto;
import it.unicas.se.affittalo.model.Message;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.MessageRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;
import it.unicas.se.affittalo.repository.UserRepository;
import it.unicas.se.affittalo.service.PhotoFiles.CheckedPhoto;

/**
 * Loads the demo data on the first launch, when the database is empty
 * (user story #90, task #92; periods and bookings added by task #101 of user
 * story #96; requests in waiting, rentals started or concluded and messages
 * added by task #168 of user story #162).
 *
 * <p>Spring calls {@link #run} once, right after the context has started:
 * that is what {@link ApplicationRunner} means. The data comes from the CSV
 * files in {@code src/main/resources/demo_data/}, read in this order, because
 * each file refers to rows of the files before it:
 * <ol>
 *   <li>{@code comuni.csv}, {@code categorie.csv}, {@code utenti.csv},
 *       {@code oggetti.csv} (task #91);</li>
 *   <li>{@code disponibilita.csv}: the periods in which an item can be
 *       rented (task #101);</li>
 *   <li>{@code prenotazioni.csv}: requests in waiting, confirmed bookings
 *       (some already started) and concluded rentals (tasks #101, #168);</li>
 *   <li>{@code messaggi.csv}: a few chats between demo users (task #168);</li>
 *   <li>{@code recensioni.csv}: reviews of concluded rentals, so a few public
 *       profiles already show an average rating and some reviews.</li>
 * </ol>
 *
 * <h2>Photos (task #140)</h2>
 * <p>The photo is required (user story #128), so every demo item gets at
 * least one. The column «foto» of {@code oggetti.csv} lists the photos of
 * the item, separated by '|', from {@code foto/annunci/}: the first is the
 * cover. When it is empty the item gets the photo of its category, named in
 * the column «foto» of {@code categorie.csv} and kept in
 * {@code foto/categorie/}. Each photo goes through the same checks as a real
 * one and gets its thumbnail in the same way ({@link PhotoFiles}).
 *
 * <p>The users have a profile photo too (task #221, user story #219): the
 * column «foto» of {@code utenti.csv} names a file of {@code foto/utenti/},
 * or is empty for a user without photo (the administrator), who then sees the
 * placeholder. As in {@link AuthService#changeProfilePhoto}, only the copy
 * {@value ItemPhoto#THUMBNAIL_WIDTH} px wide is saved.
 *
 * <h2>When it loads, and when it does nothing</h2>
 * <p>If the {@code users} table already has a row, the database is not new and
 * nothing happens: this is what keeps the data from being duplicated at the
 * second launch (criterion 2 of #90). With the "h2" profile the database is
 * created empty at every launch, so the data is loaded every time. With MySQL,
 * a database filled before task #101 already has users: to see the periods and
 * the bookings it must be emptied first (written in the README).
 *
 * <p>Cities and categories that already exist (same name and province, same
 * name) are reused instead of inserted again: the UNIQUE constraints on those
 * tables would otherwise stop the load.
 *
 * <h2>Dates relative to today</h2>
 * <p>Periods and bookings do not contain real dates but a number of days from
 * the day of the load: {@code +3} means "today + 3 days", {@code -3} "three
 * days ago". This way the demo data never expires: whenever the database is
 * created, the requests in waiting are in the future, as the rules of user
 * stories #4 and #14 require («Il noleggio non può iniziare nel passato»),
 * and the rentals already started or concluded (task #168, criterion 7 of
 * #162) are in the past. A period that starts in the past is the period in
 * which such a rental was booked. Messages, in the same way, are sent a
 * number of minutes before the load.
 *
 * <h2>The demo data follows the same rules as real data</h2>
 * <p>Periods and bookings are used to try user story #9 (criteria 2 and 3:
 * dates covered by a period, no confirmed booking on those dates) and user
 * story #14 (criteria 4 and 5). If the files broke those rules, the searches
 * would show wrong results and nobody would understand why. So the loader
 * stops with an error that names the file and the line when:
 * <ul>
 *   <li>two periods of the same item overlap;</li>
 *   <li>a booking falls, even partly, outside every period of its item;</li>
 *   <li>two confirmed or concluded bookings of the same item overlap, even by
 *       one day;</li>
 *   <li>a request in waiting starts in the past, or falls on days of a
 *       confirmed booking of the same item (the app would refuse it with
 *       «Date già prenotate»);</li>
 *   <li>a concluded rental has not ended before today, or is not paid;</li>
 *   <li>the renter is the owner of the item;</li>
 *   <li>a message is written to oneself, or by or to an unknown user;</li>
 *   <li>a date is not in the form {@code +N} or {@code -N}.</li>
 * </ul>
 * The date order (end not before start) is checked by the constructors of
 * {@link Availability} and {@link Booking}, as for the items.
 *
 * <h2>All or nothing</h2>
 * <p>Everything runs in one transaction. If a line of a file is wrong, nothing
 * is saved and the next launch tries again from an empty database.
 *
 * <h2>Passwords</h2>
 * <p>The demo users all have the password {@value #DEMO_PASSWORD}, written in
 * the README. It goes through the same {@link PasswordEncoder} (BCrypt) as a
 * real registration, so only the hash reaches the database (criterion 4 of #90).
 */
@Component
@Order(1) // First the demo data, then OverdueRentalsRunner (@Order(2)) on the loaded bookings.
public class CaricatoreDatiDemo implements ApplicationRunner {

    /** The password of every demo user, documented in the README. */
    public static final String DEMO_PASSWORD = "Demo2026!";

    private static final Logger LOG = LoggerFactory.getLogger(CaricatoreDatiDemo.class);
    private static final String FOLDER = "/demo_data/";

    private final CityRepository cities;
    private final CategoryRepository categories;
    private final UserRepository users;
    private final ItemRepository items;
    private final AvailabilityRepository availabilities;
    private final BookingRepository bookings;
    private final ItemPhotoRepository photos;
    private final MessageRepository messages;
    private final ReviewRepository reviews;
    private final PasswordEncoder passwordEncoder;

    public CaricatoreDatiDemo(CityRepository cities, CategoryRepository categories, UserRepository users,
                              ItemRepository items, AvailabilityRepository availabilities,
                              BookingRepository bookings, ItemPhotoRepository photos,
                              MessageRepository messages, ReviewRepository reviews,
                              PasswordEncoder passwordEncoder) {
        this.cities = cities;
        this.categories = categories;
        this.users = users;
        this.items = items;
        this.availabilities = availabilities;
        this.bookings = bookings;
        this.photos = photos;
        this.messages = messages;
        this.reviews = reviews;
        this.passwordEncoder = passwordEncoder;
    }

    /** Called by Spring at startup. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        load();
    }

    /**
     * Loads the demo data if the {@code users} table is empty, with the dates
     * of periods and bookings counted from today and the messages from now.
     *
     * @return {@code true} if the data was loaded, {@code false} if the
     *         database already had users and nothing was done
     * @throws IllegalStateException if a file is missing or a line is wrong
     */
    @Transactional
    public boolean load() {
        return load(LocalDateTime.now());
    }

    /**
     * Same as {@link #load()}, with the day the relative dates start from.
     * The tests pass a fixed day, so they do not depend on the clock (a test
     * that runs across midnight would otherwise see two different "today").
     * The messages are counted back from noon of that day.
     *
     * @param today the day that {@code +0} stands for
     */
    @Transactional
    public boolean load(LocalDate today) {
        return load(today.atTime(LocalTime.NOON));
    }

    /**
     * Same as {@link #load()}, with the moment the relative dates and times
     * start from (task #168): its day is {@code +0} for periods and bookings,
     * and a message sent "30 minutes ago" gets {@code now} minus 30 minutes.
     *
     * @param now the moment of the load
     */
    @Transactional
    public boolean load(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (users.count() > 0) {
            LOG.info("Dati dimostrativi non caricati: il database contiene già degli utenti");
            return false;
        }
        long start = System.nanoTime();

        Map<String, City> cityByKey = loadCities();
        Map<String, String> photoOfCategory = new HashMap<>();
        Map<String, Category> categoryByName = loadCategories(photoOfCategory);
        Map<String, User> userByEmail = loadUsers(cityByKey);
        Map<String, Item> itemByTitle = loadItems(cityByKey, categoryByName, photoOfCategory, userByEmail);
        Map<Item, List<Availability>> periodsByItem = loadAvailabilities(itemByTitle, today);
        //Noleggi conclusi indicati con oggetto e noleggiatore: servono alle recensioni
        Map<String, Booking> concludedByKey = new HashMap<>();
        int bookingCount = loadBookings(itemByTitle, userByEmail, periodsByItem, today, concludedByKey);
        int messageCount = loadMessages(userByEmail, now);
        int reviewCount = loadReviews(concludedByKey, userByEmail);

        long millis = (System.nanoTime() - start) / 1_000_000;
        // The periods of all the items together.
        int periodCount = 0;
        for (List<Availability> periodsOfItem : periodsByItem.values()) {
            periodCount += periodsOfItem.size();
        }
        LOG.info("Dati dimostrativi caricati in {} ms: {} comuni, {} categorie, {} utenti, {} oggetti, "
                        + "{} foto, {} periodi di disponibilità, {} prenotazioni ({} in attesa, {} confermate, "
                        + "{} concluse), {} messaggi, {} recensioni",
                millis, cityByKey.size(), categoryByName.size(), userByEmail.size(), itemByTitle.size(),
                photos.count(), periodCount, bookingCount, bookings.countByStatus(BookingStatus.PENDING),
                bookings.countByStatus(BookingStatus.CONFIRMED), bookings.countByStatus(BookingStatus.COMPLETED),
                messageCount, reviewCount);
        return true;
    }

    /** comuni.csv: nome;provincia;latitudine;longitudine. */
    private Map<String, City> loadCities() {
        Map<String, City> byKey = new HashMap<>();
        List<City> toSave = new ArrayList<>();
        for (Row row : read("comuni.csv", 4)) {
            String name = row.get(0);
            String province = row.get(1);
            City city = cities.findByNameAndProvince(name, province).orElse(null);
            if (city == null) {
                city = new City(name, province, row.decimal(2), row.decimal(3));
                toSave.add(city);
            }
            byKey.put(cityKey(name, province), city);
        }
        cities.saveAll(toSave);
        return byKey;
    }

    /**
     * categorie.csv: nome;foto.
     *
     * @param photoOfCategory filled here: the name of the photo of each
     *        category (task #140), by category name in lower case
     */
    private Map<String, Category> loadCategories(Map<String, String> photoOfCategory) {
        Map<String, Category> byName = new HashMap<>();
        List<Category> toSave = new ArrayList<>();
        for (Row row : read("categorie.csv", 2)) {
            String name = row.get(0);
            photoOfCategory.put(name.toLowerCase(Locale.ROOT), row.get(1));
            Category category = categories.findByNameIgnoreCase(name).orElse(null);
            if (category == null) {
                category = new Category(name);
                toSave.add(category);
            }
            byName.put(name.toLowerCase(Locale.ROOT), category);
        }
        categories.saveAll(toSave);
        return byName;
    }

    /**
     * utenti.csv: nome;cognome;email;comune;provincia;amministratore;foto. The
     * column «amministratore» is "si" or "no", like «pagata» in
     * prenotazioni.csv (task #210): it marks admin@example.com, the
     * administrator of user story #161. The column «foto» (task #221) is the
     * name of the profile photo in {@code foto/utenti/}, or empty for no photo.
     */
    private Map<String, User> loadUsers(Map<String, City> cityByKey) {
        Map<String, User> byEmail = new HashMap<>();
        for (Row row : read("utenti.csv", 7)) {
            String email = row.get(2).toLowerCase(Locale.ROOT);
            City city = row.lookup(cityByKey, cityKey(row.get(3), row.get(4)), "comune");
            // One hash per user: BCrypt adds a random salt, so the hashes are all different.
            String hash = passwordEncoder.encode(DEMO_PASSWORD);
            User user = new User(row.get(0), row.get(1), email, hash, city);
            user.setAdministrator(row.yesNo(5));
            if (!row.get(6).isEmpty()) {
                // Checked like a photo chosen in the app; only the reduced copy is kept.
                user.setProfilePhoto(readPhoto("utenti/" + row.get(6)).thumbnail());
            }
            byEmail.put(email, user);
        }
        users.saveAll(byEmail.values());
        return byEmail;
    }

    /**
     * oggetti.csv: titolo;descrizione;prezzo_giorno;cauzione;categoria;email_proprietario;comune;provincia;foto.
     *
     * <p>The items are saved first, then their photos (task #140): a photo
     * points to the id of its item.
     *
     * @return the saved items by title (lower case), because periods and
     *         bookings refer to an item by its title; for this reason two
     *         items with the same title are refused
     */
    private Map<String, Item> loadItems(Map<String, City> cityByKey, Map<String, Category> categoryByName,
                                        Map<String, String> photoOfCategory, Map<String, User> userByEmail) {
        // LinkedHashMap, not HashMap: saveAll then saves the items in the order
        // of the file, so the ids grow in that order too. Many demo items get
        // the same publication date (they are created within the same instant,
        // above all on Windows), and the list breaks those ties by id.
        Map<String, Item> byTitle = new LinkedHashMap<>();
        // The photo names of each item, read from its line (task #140).
        Map<Item, String[]> photoNames = new HashMap<>();
        for (Row row : read("oggetti.csv", 9)) {
            Category category = row.lookup(categoryByName, row.get(4).toLowerCase(Locale.ROOT), "categoria");
            User owner = row.lookup(userByEmail, row.get(5).toLowerCase(Locale.ROOT), "proprietario");
            City city = row.lookup(cityByKey, cityKey(row.get(6), row.get(7)), "comune");
            Item item;
            try {
                item = new Item(row.get(0), row.get(1), row.decimal(2), row.decimal(3), owner, category, city);
            } catch (IllegalArgumentException wrong) {
                throw row.error(wrong.getMessage());
            }
            if (byTitle.put(itemKey(row.get(0)), item) != null) {
                throw row.error("titolo ripetuto: \"" + row.get(0) + "\" (periodi e prenotazioni "
                        + "indicano l'oggetto con il titolo, che deve quindi essere unico)");
            }
            photoNames.put(item, row.photoNames(8, photoOfCategory.get(category.getName().toLowerCase(Locale.ROOT))));
        }
        items.saveAll(byTitle.values());
        savePhotos(photoNames);
        return byTitle;
    }

    /**
     * Saves the photos of the items (task #140). The position is the index
     * in the column «foto»: 0, the first name, is the cover, as in
     * {@link ListingService}.
     *
     * <p>A category photo is the cover of many items: it is read and checked
     * once, then the same bytes are used for each item (every item still has
     * its own row in {@code item_photos}).
     *
     * @param photoNames the photo names of each saved item: of its own photos
     *        in {@code foto/annunci/}, or of its category photo in {@code foto/categorie/}
     */
    private void savePhotos(Map<Item, String[]> photoNames) {
        Map<String, CheckedPhoto> checked = new HashMap<>();
        List<ItemPhoto> toSave = new ArrayList<>();
        for (Map.Entry<Item, String[]> entry : photoNames.entrySet()) {
            String[] names = entry.getValue();
            for (int position = 0; position < names.length; position++) {
                String name = names[position];
                // Read from the folder only the first time this photo is met.
                CheckedPhoto photo = checked.get(name);
                if (photo == null) {
                    photo = readPhoto(name);
                    checked.put(name, photo);
                }
                toSave.add(new ItemPhoto(entry.getKey(), position, photo.contentType(), photo.data(), photo.thumbnail()));
            }
        }
        photos.saveAll(toSave);
    }

    /**
     * Reads one photo of the demo folder and checks it with {@link PhotoFiles},
     * which also makes the thumbnail.
     *
     * @param path the path inside {@code foto/}, for example {@code annunci/castello-gonfiabile-1.jpg}
     *             or {@code utenti/mario-rossi.jpg}
     */
    private static CheckedPhoto readPhoto(String path) {
        try (InputStream in = CaricatoreDatiDemo.class.getResourceAsStream(FOLDER + "foto/" + path)) {
            if (in == null) {
                throw new IllegalStateException("Foto dei dati dimostrativi non trovata: " + FOLDER + "foto/" + path);
            }
            return PhotoFiles.check(in.readAllBytes());
        } catch (IOException failure) {
            throw new UncheckedIOException("Lettura non riuscita: " + FOLDER + "foto/" + path, failure);
        } catch (InvalidListingDataException wrong) {
            throw new IllegalStateException("Foto dei dati dimostrativi non valida: " + path + " (" + wrong.getMessage() + ")");
        }
    }

    /**
     * disponibilita.csv: titolo_oggetto;inizio;fine (task #101).
     *
     * <p>Each line is one period of an item; an item can have more lines, or
     * none (it then never appears in a search with dates, user story #9).
     * A period can start in the past ({@code -N}, task #168) when it holds a
     * rental already started or concluded: it is the period in which that
     * rental was booked. For the searches only the days from today count.
     *
     * @return the saved periods grouped by item, used by
     *         {@link #loadBookings} to check that every booking falls inside one
     */
    private Map<Item, List<Availability>> loadAvailabilities(Map<String, Item> itemByTitle, LocalDate today) {
        Map<Item, List<Availability>> byItem = new HashMap<>();
        List<Availability> toSave = new ArrayList<>();
        for (Row row : read("disponibilita.csv", 3)) {
            Item item = row.lookup(itemByTitle, itemKey(row.get(0)), "oggetto");
            Availability period;
            try {
                // The constructor refuses an end before the start (criterion 3 of #96).
                period = new Availability(item, row.relativeDate(1, today), row.relativeDate(2, today));
            } catch (IllegalArgumentException wrong) {
                throw row.error("data di fine precedente alla data di inizio");
            }
            List<Availability> periodsOfItem = byItem.computeIfAbsent(item, key -> new ArrayList<>());
            for (Availability other : periodsOfItem) {
                if (overlap(period.getStartDate(), period.getEndDate(), other.getStartDate(), other.getEndDate())) {
                    throw row.error("periodo sovrapposto a un altro dello stesso oggetto");
                }
            }
            periodsOfItem.add(period);
            toSave.add(period);
        }
        availabilities.saveAll(toSave);
        return byItem;
    }

    /**
     * prenotazioni.csv: titolo_oggetto;email_noleggiatore;inizio;fine;stato;pagata (tasks #101, #193, #168).
     *
     * <p>Each booking is created as a real one would be: {@link Booking}
     * copies price and deposit from the item and computes the total, and the
     * status starts as PENDING. Then the loader takes it, line by line, along
     * the same path as the app:
     * <ul>
     *   <li>PENDING («In attesa», task #168): nothing more. The request starts
     *       today or later, and its days are free of confirmed bookings,
     *       otherwise the app would refuse it («Il noleggio non può iniziare
     *       nel passato», «Date già prenotate»). Two requests in waiting can
     *       share days, as in the app: accepting one rejects the other (#176);</li>
     *   <li>CONFIRMED: {@link Booking#confirm()}. The dates can be in the past
     *       (task #168): a rental already started, still to be concluded with
     *       the two confirmations of the return (a later story);</li>
     *   <li>COMPLETED («Conclusa», task #168): confirm(), pay(), then
     *       {@link Booking#complete()}. The rental ended before today and was
     *       paid, so these bookings can be used for the reviews.</li>
     * </ul>
     * The other statuses (rejected, in progress, cancelled) are not accepted.
     *
     * <p>The column «pagata» ("si" or "no", task #193) marks the confirmed
     * bookings already paid: the loader calls {@link Booking#pay()} after
     * confirm(), the same path as a real payment. A PENDING booking cannot
     * be paid, so "si" on a PENDING line is an error in the file, and "no" on
     * a COMPLETED line too.
     *
     * @param concludedByKey filled here: the concluded rentals, by item title
     *        and renter email ({@link #rentalKey}), for {@code recensioni.csv}
     * @return the number of bookings saved
     */
    private int loadBookings(Map<String, Item> itemByTitle, Map<String, User> userByEmail,
                             Map<Item, List<Availability>> periodsByItem, LocalDate today,
                             Map<String, Booking> concludedByKey) {
        // The bookings that occupy the item: confirmed (also started) and concluded.
        Map<Item, List<Booking>> occupiedByItem = new HashMap<>();
        // The requests in waiting, checked at the end against the confirmed
        // bookings, which may come later in the file.
        List<Map.Entry<Booking, Row>> pending = new ArrayList<>();
        List<Booking> toSave = new ArrayList<>();
        for (Row row : read("prenotazioni.csv", 6)) {
            Item item = row.lookup(itemByTitle, itemKey(row.get(0)), "oggetto");
            User renter = row.lookup(userByEmail, row.get(1).toLowerCase(Locale.ROOT), "noleggiatore");
            BookingStatus status = row.status(4);
            boolean paid = row.yesNo(5);

            // An owner does not rent their own item (criterion 7 of #14). Emails are unique.
            if (renter.getEmail().equals(item.getOwner().getEmail())) {
                throw row.error("il noleggiatore è il proprietario dell'oggetto");
            }

            Booking booking;
            try {
                booking = new Booking(item, renter, row.relativeDate(2, today), row.relativeDate(3, today));
            } catch (IllegalArgumentException wrong) {
                throw row.error(wrong.getMessage());
            }

            // The whole booking inside one period of the item (criterion 4 of #14).
            List<Availability> periods = periodsByItem.getOrDefault(item, List.of());
            boolean inside = false;
            for (Availability period : periods) {
                boolean startsInside = !booking.getStartDate().isBefore(period.getStartDate());
                boolean endsInside = !booking.getEndDate().isAfter(period.getEndDate());
                if (startsInside && endsInside) {
                    inside = true;
                }
            }
            if (!inside) {
                throw row.error("date fuori dai periodi di disponibilità dell'oggetto");
            }

            // A PENDING booking cannot be paid, a concluded one must be (task #168).
            if (paid && status == BookingStatus.PENDING) {
                throw row.error("solo una prenotazione confermata può essere già pagata");
            }
            if (!paid && status == BookingStatus.COMPLETED) {
                throw row.error("una prenotazione conclusa deve essere pagata");
            }

            if (status == BookingStatus.PENDING) {
                // The rule of the request (#14): it cannot start in the past.
                if (booking.getStartDate().isBefore(today)) {
                    throw row.error("una richiesta in attesa non può iniziare nel passato");
                }
                pending.add(Map.entry(booking, row));
            } else {
                // No two rentals of an item on the same day (criterion 5 of #14).
                List<Booking> occupied = occupiedByItem.computeIfAbsent(item, key -> new ArrayList<>());
                for (Booking other : occupied) {
                    if (overlap(booking.getStartDate(), booking.getEndDate(),
                            other.getStartDate(), other.getEndDate())) {
                        throw row.error("date sovrapposte a un'altra prenotazione confermata o conclusa "
                                + "dello stesso oggetto");
                    }
                }
                occupied.add(booking);
                booking.confirm();
                if (paid) {
                    booking.pay();
                }
                if (status == BookingStatus.COMPLETED) {
                    // Concluded: the rental is over (task #168).
                    if (!booking.getEndDate().isBefore(today)) {
                        throw row.error("una prenotazione conclusa deve finire prima di oggi");
                    }
                    booking.complete();
                    //La recensione indica il noleggio con oggetto e noleggiatore, quindi la coppia deve essere unica
                    String key = rentalKey(row.get(0), renter.getEmail());
                    if (concludedByKey.put(key, booking) != null) {
                        throw row.error("noleggio concluso ripetuto per lo stesso oggetto e noleggiatore "
                                + "(le recensioni lo indicano con oggetto e noleggiatore)");
                    }
                }
            }
            toSave.add(booking);
        }

        // A request in waiting on days already confirmed would be refused by
        // the app («Date già prenotate»), so it cannot be in the demo data.
        for (Map.Entry<Booking, Row> entry : pending) {
            Booking request = entry.getKey();
            for (Booking other : occupiedByItem.getOrDefault(request.getItem(), List.of())) {
                if (overlap(request.getStartDate(), request.getEndDate(), other.getStartDate(), other.getEndDate())) {
                    throw entry.getValue().error("richiesta in attesa su date già prenotate dello stesso oggetto");
                }
            }
        }
        bookings.saveAll(toSave);
        return toSave.size();
    }

    /**
     * messaggi.csv: email_mittente;email_destinatario;testo;minuti_fa (task #168).
     *
     * <p>Each line is one message, sent {@code minuti_fa} minutes before
     * {@code now}. The messages between the same two users, in either
     * direction, are one chat (user story #152), so the file holds a few
     * chats; the order of the lines does not matter, the chat is sorted by
     * the time of sending. The text cannot contain ';', the separator.
     *
     * <p>Each message goes through the constructor of {@link Message}, so a
     * blank text, a text of more than 1000 characters or a message to
     * oneself stops the load with the line.
     *
     * <p>Read or not (criterion 2 of #162): a message is read when its
     * recipient wrote again in the same chat after it, because they must
     * have opened the chat to answer. So the last messages of a chat, those
     * still without an answer, are unread, as in a real chat.
     *
     * @return the number of messages saved
     */
    private int loadMessages(Map<String, User> userByEmail, LocalDateTime now) {
        List<Message> toSave = new ArrayList<>();
        for (Row row : read("messaggi.csv", 4)) {
            User sender = row.lookup(userByEmail, row.get(0).toLowerCase(Locale.ROOT), "mittente");
            User recipient = row.lookup(userByEmail, row.get(1).toLowerCase(Locale.ROOT), "destinatario");
            // A chat is between two users (criterion 4 of #162). Emails are unique.
            if (sender.getEmail().equals(recipient.getEmail())) {
                throw row.error("mittente e destinatario sono lo stesso utente");
            }
            try {
                toSave.add(new Message(sender, recipient, row.get(2), now.minusMinutes(row.minutes(3))));
            } catch (IllegalArgumentException wrong) {
                throw row.error(wrong.getMessage());
            }
        }
        for (Message message : toSave) {
            // A message is "read" if its recipient answered later.
            boolean answered = false;
            for (Message other : toSave) {
                boolean isReply = other.getSender() == message.getRecipient()
                        && other.getRecipient() == message.getSender();
                boolean later = other.getSentAt().isAfter(message.getSentAt());
                if (isReply && later) {
                    answered = true;
                }
            }
            if (answered) {
                message.markAsRead();
            }
        }
        messages.saveAll(toSave);
        return toSave.size();
    }

    /**
     * recensioni.csv: titolo_oggetto;email_noleggiatore;email_autore;voto;commento.
     *
     * <p>Each line is one review of a concluded rental of prenotazioni.csv,
     * found by item title and renter. The same rules as {@link ReviewService}:
     * only a concluded rental, the author is one of its two sides (the
     * recipient is the other one), one review per author and rental, rating
     * from 1 to 5, comment optional. The comment cannot contain ';'.
     *
     * <p>The review gets the evening of the last day of the rental as its
     * date: always before today, because a concluded rental ended before today.
     *
     * @return the number of reviews saved
     */
    private int loadReviews(Map<String, Booking> concludedByKey, Map<String, User> userByEmail) {
        List<Review> toSave = new ArrayList<>();
        //Coppie noleggio-autore già lette: una sola recensione per autore e noleggio
        Set<String> written = new HashSet<>();
        for (Row row : read("recensioni.csv", 5)) {
            //Il noleggio deve essere tra quelli conclusi
            Booking booking = row.lookup(concludedByKey, rentalKey(row.get(0), row.get(1)), "noleggio concluso");
            User author = row.lookup(userByEmail, row.get(2).toLowerCase(Locale.ROOT), "autore");
            User renter = booking.getRenter();
            User owner = booking.getItem().getOwner();

            //Il destinatario è l'altra parte del noleggio
            User recipient;
            if (author.getEmail().equals(renter.getEmail())) {
                recipient = owner;
            } else if (author.getEmail().equals(owner.getEmail())) {
                recipient = renter;
            } else {
                throw row.error("l'autore non è né il noleggiatore né il proprietario dell'oggetto");
            }

            if (!written.add(rentalKey(row.get(0), row.get(1)) + "|" + author.getEmail())) {
                throw row.error("recensione ripetuta: lo stesso autore ha già recensito questo noleggio");
            }

            int rating;
            try {
                rating = Integer.parseInt(row.get(3));
            } catch (NumberFormatException notANumber) {
                throw row.error("voto non valido: \"" + row.get(3) + "\"");
            }

            //La sera dell'ultimo giorno del noleggio
            LocalDateTime createdAt = booking.getEndDate().atTime(20, 0);
            try {
                //Il costruttore controlla voto (1-5) e lunghezza del commento
                toSave.add(new Review(booking, author, recipient, rating, row.get(4), createdAt));
            } catch (IllegalArgumentException wrong) {
                throw row.error(wrong.getMessage());
            }
        }
        reviews.saveAll(toSave);
        return toSave.size();
    }

    /**
     * Two periods overlap if they share at least one day. Both ends are
     * included, so 1–5 and 5–9 overlap (day 5), while 1–5 and 6–9 do not.
     */
    static boolean overlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
        return !startA.isAfter(endB) && !startB.isAfter(endA);
    }

    private static String cityKey(String name, String province) {
        return name.trim().toLowerCase(Locale.ROOT) + "|" + province.trim().toUpperCase(Locale.ROOT);
    }

    private static String itemKey(String title) {
        return title.trim().toLowerCase(Locale.ROOT);
    }

    //Chiave di un noleggio concluso: titolo dell'oggetto e email del noleggiatore
    private static String rentalKey(String title, String renterEmail) {
        return itemKey(title) + "|" + renterEmail.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Reads a CSV file of the demo folder: UTF-8, fields separated by ';', the
     * first line is the header and is skipped, empty lines are ignored.
     */
    private static List<Row> read(String file, int columns) {
        InputStream in = CaricatoreDatiDemo.class.getResourceAsStream(FOLDER + file);
        if (in == null) {
            throw new IllegalStateException("File dei dati dimostrativi non trovato: " + FOLDER + file);
        }
        List<Row> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            reader.readLine(); // header
            String line;
            int number = 1;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.isBlank()) {
                    continue;
                }
                Row row = new Row(file, number, line.split(";", -1));
                if (row.fields.length != columns) {
                    throw row.error("attese " + columns + " colonne, trovate " + row.fields.length);
                }
                rows.add(row);
            }
        } catch (IOException failure) {
            throw new UncheckedIOException("Lettura non riuscita: " + FOLDER + file, failure);
        }
        return rows;
    }

    /** One line of a CSV file, with its position for the error messages. */
    private record Row(String file, int number, String[] fields) {

        String get(int column) {
            return fields[column].trim();
        }

        BigDecimal decimal(int column) {
            try {
                return new BigDecimal(get(column));
            } catch (NumberFormatException notANumber) {
                throw error("numero non valido: \"" + get(column) + "\"");
            }
        }

        /**
         * A date written as days from today: "+0" is today, "+3" is three days
         * later, "-3" three days ago (task #168: rentals already started or
         * concluded). Whether a date may be in the past is checked by the
         * caller, which knows the status of the booking.
         */
        LocalDate relativeDate(int column, LocalDate today) {
            String text = get(column);
            if (!text.matches("[+-]\\d{1,4}")) {
                throw error("data non valida: \"" + text + "\" (attesa nella forma +N o -N, giorni da oggi)");
            }
            long days = Long.parseLong(text.substring(1));
            // "-N" is N days ago, "+N" is N days from today.
            if (text.startsWith("-")) {
                return today.minusDays(days);
            }
            return today.plusDays(days);
        }

        /** «minuti_fa» of messaggi.csv (task #168): a whole number of minutes, 0 or more. */
        long minutes(int column) {
            String text = get(column);
            if (!text.matches("\\d{1,6}")) {
                throw error("minuti non validi: \"" + text + "\" (atteso un numero intero, 0 o più)");
            }
            return Long.parseLong(text);
        }

        /**
         * The column «foto» of oggetti.csv (task #140): from 1 to 5 names
         * separated by '|', each a file of {@code foto/annunci/}. When it is
         * empty, the photo of the category, a file of {@code foto/categorie/}.
         *
         * @return the paths inside {@code foto/}, the cover first
         */
        String[] photoNames(int column, String categoryPhoto) {
            if (get(column).isEmpty()) {
                return new String[] { "categorie/" + categoryPhoto };
            }
            String[] names = get(column).split("\\|");
            if (!ItemPhoto.isValidNumberOfPhotos(names.length)) {
                throw error("da 1 a " + ItemPhoto.MAX_PHOTOS_PER_ITEM + " foto per oggetto, trovate " + names.length);
            }
            for (int i = 0; i < names.length; i++) {
                names[i] = "annunci/" + names[i].trim();
            }
            return names;
        }

        /**
         * "PENDING", "CONFIRMED" or "COMPLETED" (the last added by task #168),
         * the names of {@link BookingStatus} as in the database.
         */
        BookingStatus status(int column) {
            String text = get(column).toUpperCase(Locale.ROOT);
            if (!text.equals(BookingStatus.PENDING.name()) && !text.equals(BookingStatus.CONFIRMED.name())
                    && !text.equals(BookingStatus.COMPLETED.name())) {
                throw error("stato non ammesso nei dati dimostrativi: \"" + get(column)
                        + "\" (ammessi PENDING, CONFIRMED e COMPLETED)");
            }
            return BookingStatus.valueOf(text);
        }

        /** "si" or "no" (task #193), in any case; anything else is an error in the file. */
        boolean yesNo(int column) {
            String text = get(column).toLowerCase(Locale.ROOT);
            if (!text.equals("si") && !text.equals("no")) {
                throw error("valore non ammesso: \"" + get(column) + "\" (ammessi si e no)");
            }
            return text.equals("si");
        }

        <T> T lookup(Map<String, T> map, String key, String what) {
            T value = map.get(key);
            if (value == null) {
                throw error(what + " sconosciuto: " + key);
            }
            return value;
        }

        IllegalStateException error(String message) {
            return new IllegalStateException(file + ", riga " + number + ": " + message);
        }
    }
}
