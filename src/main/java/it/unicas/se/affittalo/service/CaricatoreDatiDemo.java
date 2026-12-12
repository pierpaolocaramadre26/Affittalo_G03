package it.unicas.se.affittalo.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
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
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;
import it.unicas.se.affittalo.service.PhotoFiles.CheckedPhoto;

/**
 * Loads the demo data on the first launch, when the database is empty
 * (user story #90, task #92; periods and bookings added by task #101 of user
 * story #96).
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
 *   <li>{@code prenotazioni.csv}: bookings already confirmed (task #101).</li>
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
 * the day of the load: {@code +3} means "today + 3 days". This way the demo
 * data never expires: whenever the database is created, the periods start
 * today or later and the bookings are in the future, as the rules of user
 * stories #4 and #14 require («Il periodo non può iniziare nel passato», «Il
 * noleggio non può iniziare nel passato»).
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
 *   <li>two confirmed bookings of the same item overlap, even by one day;</li>
 *   <li>the renter is the owner of the item;</li>
 *   <li>a date is not in the form {@code +N}.</li>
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
    private final PasswordEncoder passwordEncoder;

    public CaricatoreDatiDemo(CityRepository cities, CategoryRepository categories, UserRepository users,
                              ItemRepository items, AvailabilityRepository availabilities,
                              BookingRepository bookings, ItemPhotoRepository photos,
                              PasswordEncoder passwordEncoder) {
        this.cities = cities;
        this.categories = categories;
        this.users = users;
        this.items = items;
        this.availabilities = availabilities;
        this.bookings = bookings;
        this.photos = photos;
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
     * of periods and bookings counted from today.
     *
     * @return {@code true} if the data was loaded, {@code false} if the
     *         database already had users and nothing was done
     * @throws IllegalStateException if a file is missing or a line is wrong
     */
    @Transactional
    public boolean load() {
        return load(LocalDate.now());
    }

    /**
     * Same as {@link #load()}, with the day the relative dates start from.
     * The tests pass a fixed day, so they do not depend on the clock (a test
     * that runs across midnight would otherwise see two different "today").
     *
     * @param today the day that {@code +0} stands for
     */
    @Transactional
    public boolean load(LocalDate today) {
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
        int bookingCount = loadBookings(itemByTitle, userByEmail, periodsByItem, today);

        long millis = (System.nanoTime() - start) / 1_000_000;
        int periodCount = periodsByItem.values().stream().mapToInt(List::size).sum();
        LOG.info("Dati dimostrativi caricati in {} ms: {} comuni, {} categorie, {} utenti, {} oggetti, "
                        + "{} foto, {} periodi di disponibilità, {} prenotazioni ({} confermate)",
                millis, cityByKey.size(), categoryByName.size(), userByEmail.size(), itemByTitle.size(),
                photos.count(), periodCount, bookingCount, bookings.countByStatus(BookingStatus.CONFIRMED));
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

    /** utenti.csv: nome;cognome;email;comune;provincia. */
    private Map<String, User> loadUsers(Map<String, City> cityByKey) {
        Map<String, User> byEmail = new HashMap<>();
        for (Row row : read("utenti.csv", 5)) {
            String email = row.get(2).toLowerCase(Locale.ROOT);
            City city = row.lookup(cityByKey, cityKey(row.get(3), row.get(4)), "comune");
            // One hash per user: BCrypt adds a random salt, so the ten hashes are all different.
            String hash = passwordEncoder.encode(DEMO_PASSWORD);
            byEmail.put(email, new User(row.get(0), row.get(1), email, hash, city));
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
                CheckedPhoto photo = checked.computeIfAbsent(names[position], CaricatoreDatiDemo::readPhoto);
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
     * prenotazioni.csv: titolo_oggetto;email_noleggiatore;inizio;fine;stato;pagata (task #101, #193).
     *
     * <p>Each booking is created as a real one would be: {@link Booking}
     * copies price and deposit from the item and computes the total, and the
     * status starts as PENDING. For the lines with status CONFIRMED the loader
     * then calls {@link Booking#confirm()}. Only PENDING and CONFIRMED are
     * accepted: the other statuses (rejected, in progress, completed,
     * cancelled) need dates in the past or a story still to come (#15).
     *
     * <p>The column «pagata» ("si" or "no", task #193) marks the confirmed
     * bookings already paid: the loader calls {@link Booking#pay()} after
     * confirm(), the same path as a real payment. A PENDING booking cannot
     * be paid, so "si" on a PENDING line is an error in the file.
     *
     * @return the number of bookings saved
     */
    private int loadBookings(Map<String, Item> itemByTitle, Map<String, User> userByEmail,
                             Map<Item, List<Availability>> periodsByItem, LocalDate today) {
        Map<Item, List<Booking>> confirmedByItem = new HashMap<>();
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
            boolean inside = periods.stream().anyMatch(period ->
                    !booking.getStartDate().isBefore(period.getStartDate())
                            && !booking.getEndDate().isAfter(period.getEndDate()));
            if (!inside) {
                throw row.error("date fuori dai periodi di disponibilità dell'oggetto");
            }

            if (status == BookingStatus.CONFIRMED) {
                // No two confirmed bookings of an item on the same day (criterion 5 of #14).
                List<Booking> confirmed = confirmedByItem.computeIfAbsent(item, key -> new ArrayList<>());
                for (Booking other : confirmed) {
                    if (overlap(booking.getStartDate(), booking.getEndDate(),
                            other.getStartDate(), other.getEndDate())) {
                        throw row.error("date sovrapposte a un'altra prenotazione confermata dello stesso oggetto");
                    }
                }
                booking.confirm();
                confirmed.add(booking);
            }

            // Already paid (task #193): only a confirmed booking can be paid.
            if (paid) {
                if (status != BookingStatus.CONFIRMED) {
                    throw row.error("solo una prenotazione confermata può essere già pagata");
                }
                booking.pay();
            }
            toSave.add(booking);
        }
        bookings.saveAll(toSave);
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
         * later. Negative numbers are refused, so no demo date is in the past.
         */
        LocalDate relativeDate(int column, LocalDate today) {
            String text = get(column);
            if (!text.matches("\\+\\d{1,4}")) {
                throw error("data non valida: \"" + text + "\" (attesa nella forma +N, giorni da oggi)");
            }
            return today.plusDays(Long.parseLong(text.substring(1)));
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

        /** "CONFIRMED" or "PENDING", the names of {@link BookingStatus} as in the database. */
        BookingStatus status(int column) {
            String text = get(column).toUpperCase(Locale.ROOT);
            if (!text.equals(BookingStatus.CONFIRMED.name()) && !text.equals(BookingStatus.PENDING.name())) {
                throw error("stato non ammesso nei dati dimostrativi: \"" + get(column)
                        + "\" (ammessi CONFIRMED e PENDING)");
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
