package it.unicas.se.affittalo.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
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

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Loads the demo data on the first launch, when the database is empty
 * (user story #90, task #92).
 *
 * <p>Spring calls {@link #run} once, right after the context has started:
 * that is what {@link ApplicationRunner} means. The data comes from the four
 * CSV files in {@code src/main/resources/demo_data/} (task #91).
 *
 * <h2>When it loads, and when it does nothing</h2>
 * <p>If the {@code users} table already has a row, the database is not new and
 * nothing happens: this is what keeps the data from being duplicated at the
 * second launch (criterion 2). With the "h2" profile the database is created
 * empty at every launch, so the data is loaded every time.
 *
 * <p>Cities and categories that already exist (same name and province, same
 * name) are reused instead of inserted again: the UNIQUE constraints on those
 * tables would otherwise stop the load.
 *
 * <h2>All or nothing</h2>
 * <p>Everything runs in one transaction. If a line of a file is wrong, nothing
 * is saved and the next launch tries again from an empty database.
 *
 * <h2>Passwords</h2>
 * <p>The demo users all have the password {@value #DEMO_PASSWORD}, written in
 * the README. It goes through the same {@link PasswordEncoder} (BCrypt) as a
 * real registration, so only the hash reaches the database (criterion 4).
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
    private final PasswordEncoder passwordEncoder;

    public CaricatoreDatiDemo(CityRepository cities, CategoryRepository categories, UserRepository users,
                              ItemRepository items, PasswordEncoder passwordEncoder) {
        this.cities = cities;
        this.categories = categories;
        this.users = users;
        this.items = items;
        this.passwordEncoder = passwordEncoder;
    }

    /** Called by Spring at startup. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        load();
    }

    /**
     * Loads the demo data if the {@code users} table is empty.
     *
     * @return {@code true} if the data was loaded, {@code false} if the
     *         database already had users and nothing was done
     * @throws IllegalStateException if a file is missing or a line is wrong
     */
    @Transactional
    public boolean load() {
        if (users.count() > 0) {
            LOG.info("Dati dimostrativi non caricati: il database contiene già degli utenti");
            return false;
        }
        long start = System.nanoTime();

        Map<String, City> cityByKey = loadCities();
        Map<String, Category> categoryByName = loadCategories();
        Map<String, User> userByEmail = loadUsers(cityByKey);
        int itemCount = loadItems(cityByKey, categoryByName, userByEmail);

        long millis = (System.nanoTime() - start) / 1_000_000;
        LOG.info("Dati dimostrativi caricati in {} ms: {} comuni, {} categorie, {} utenti, {} oggetti",
                millis, cityByKey.size(), categoryByName.size(), userByEmail.size(), itemCount);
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

    /** categorie.csv: nome. */
    private Map<String, Category> loadCategories() {
        Map<String, Category> byName = new HashMap<>();
        List<Category> toSave = new ArrayList<>();
        for (Row row : read("categorie.csv", 1)) {
            String name = row.get(0);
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

    /** oggetti.csv: titolo;descrizione;prezzo_giorno;cauzione;categoria;email_proprietario;comune;provincia. */
    private int loadItems(Map<String, City> cityByKey, Map<String, Category> categoryByName,
                          Map<String, User> userByEmail) {
        List<Item> toSave = new ArrayList<>();
        for (Row row : read("oggetti.csv", 8)) {
            Category category = row.lookup(categoryByName, row.get(4).toLowerCase(Locale.ROOT), "categoria");
            User owner = row.lookup(userByEmail, row.get(5).toLowerCase(Locale.ROOT), "proprietario");
            City city = row.lookup(cityByKey, cityKey(row.get(6), row.get(7)), "comune");
            try {
                toSave.add(new Item(row.get(0), row.get(1), row.decimal(2), row.decimal(3), owner, category, city));
            } catch (IllegalArgumentException wrong) {
                throw row.error(wrong.getMessage());
            }
        }
        items.saveAll(toSave);
        return toSave.size();
    }

    private static String cityKey(String name, String province) {
        return name.trim().toLowerCase(Locale.ROOT) + "|" + province.trim().toUpperCase(Locale.ROOT);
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
