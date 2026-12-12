package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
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

/**
 * The demo data loader on H2 (user story #90). Basic checks; the full test of
 * the second launch is task #93.
 *
 * <p>The tests in the second half check the periods of availability and the
 * confirmed bookings added by task #101 (user story #96, criterion 8). They
 * load with a fixed day, {@link #TODAY}, so the expected dates do not depend
 * on when the test runs.
 *
 * <p>The tests marked #140 check the photos: every item has at least one,
 * five items have a gallery, and the items shown first in the list have
 * photos of their own.
 *
 * <p>Spring may already have run the loader at startup, so each test first
 * empties the tables: every test starts from a new, empty database. The test
 * transaction is rolled back at the end, as always with {@code @DataJpaTest}.
 */
@DataJpaTest
@Import({ CaricatoreDatiDemo.class, PasswordConfig.class })
@DisplayName("Demo data loader on H2")
class CaricatoreDatiDemoTest {

    /** The day passed to {@code load(LocalDate)}: "+0" in the CSV files. */
    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    @Autowired private CaricatoreDatiDemo loader;
    @Autowired private CityRepository cities;
    @Autowired private CategoryRepository categories;
    @Autowired private UserRepository users;
    @Autowired private ItemRepository items;
    @Autowired private AvailabilityRepository availabilities;
    @Autowired private BookingRepository bookings;
    @Autowired private ItemPhotoRepository photos;
    @Autowired private PasswordEncoder encoder;

    @BeforeEach
    void emptyDatabase() {
        // Bookings, periods and photos first: they point to the items (foreign keys).
        bookings.deleteAllInBatch();
        photos.deleteAllInBatch();
        availabilities.deleteAllInBatch();
        items.deleteAllInBatch();
        users.deleteAllInBatch();
        categories.deleteAllInBatch();
        cities.deleteAllInBatch();
    }

    @Test
    @DisplayName("an empty database gets at least 200 items, 8 categories, 10 users, 50 cities, in under 10 s")
    void loadsTheRequiredQuantities() {
        long start = System.nanoTime();
        assertTrue(loader.load());
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertTrue(items.count() >= 200, "items: " + items.count());
        assertEquals(8, categories.count());
        assertEquals(10, users.count());
        assertEquals(50, cities.count());
        assertTrue(elapsed.toSeconds() < 10, "load took " + elapsed.toMillis() + " ms");
    }

    @Test
    @DisplayName("the second load does nothing: no duplicates")
    void secondLoadDoesNotDuplicate() {
        assertTrue(loader.load());
        long itemCount = items.count();
        long periodCount = availabilities.count();
        long bookingCount = bookings.count();
        long photoCount = photos.count();

        assertFalse(loader.load());

        assertEquals(photoCount, photos.count());
        assertEquals(itemCount, items.count());
        assertEquals(periodCount, availabilities.count());
        assertEquals(bookingCount, bookings.count());
        assertEquals(8, categories.count());
        assertEquals(10, users.count());
        assertEquals(50, cities.count());
    }

    @Test
    @DisplayName("demo passwords are BCrypt hashes of the documented password")
    void passwordsAreHashed() {
        loader.load();
        for (User user : users.findAll()) {
            assertNotEquals(CaricatoreDatiDemo.DEMO_PASSWORD, user.getPasswordHash());
            assertTrue(user.getPasswordHash().startsWith("$2"), user.getEmail());
            assertTrue(encoder.matches(CaricatoreDatiDemo.DEMO_PASSWORD, user.getPasswordHash()), user.getEmail());
        }
    }

    @Test
    @DisplayName("every item is in a city with coordinates inside Italy")
    void everyItemHasARealCity() {
        loader.load();
        for (Item item : items.findAll()) {
            City city = item.getCity();
            assertTrue(between(city.getLatitude(), "35.4", "47.1"), city + " latitude " + city.getLatitude());
            assertTrue(between(city.getLongitude(), "6.6", "18.6"), city + " longitude " + city.getLongitude());
        }
    }

    // ---------------------------------------------------------------------------------
    // Task #101: periods of availability and confirmed bookings (user story #96, criterion 8)
    // ---------------------------------------------------------------------------------

    @Test
    @DisplayName("#101: periods and at least 5 confirmed bookings are loaded")
    void loadsPeriodsAndConfirmedBookings() {
        assertTrue(loader.load(TODAY));

        assertTrue(availabilities.count() > 0, "no periods");
        assertTrue(bookings.countByStatus(BookingStatus.CONFIRMED) >= 5,
                "confirmed bookings: " + bookings.countByStatus(BookingStatus.CONFIRMED));
        for (Booking booking : bookings.findAll()) {
            assertEquals(BookingStatus.CONFIRMED, booking.getStatus(), booking.toString());
            assertEquals("Confermata", booking.getStatus().getLabel());
        }
    }

    @Test
    @DisplayName("#101: dates are counted from the day of the load (\"+0\" = today), never in the past")
    void datesAreRelativeToToday() {
        loader.load(TODAY);

        // First line of disponibilita.csv: "Trapano a percussione Bosch;+0;+20".
        Availability first = periodsByTitle().get("Trapano a percussione Bosch").get(0);
        assertEquals(TODAY, first.getStartDate());
        assertEquals(TODAY.plusDays(20), first.getEndDate());

        // Rules of #4 and #14: no period and no booking starts before today.
        for (Availability period : availabilities.findAll()) {
            assertFalse(period.getStartDate().isBefore(TODAY), period.toString());
        }
        for (Booking booking : bookings.findAll()) {
            assertFalse(booking.getStartDate().isBefore(TODAY), booking.toString());
        }
    }

    @Test
    @DisplayName("#101: loaded on another day, the same data moves with it and does not expire")
    void sameDataOnAnotherDay() {
        LocalDate later = TODAY.plusYears(1);
        loader.load(later);

        Availability first = periodsByTitle().get("Trapano a percussione Bosch").get(0);
        assertEquals(later, first.getStartDate());
    }

    @Test
    @DisplayName("#101: some items have no period, so a search with dates (#9) really filters")
    void someItemsHaveNoPeriod() {
        loader.load(TODAY);

        Set<Long> itemsWithPeriod = new HashSet<>();
        for (Availability period : availabilities.findAll()) {
            itemsWithPeriod.add(period.getItem().getId());
        }
        assertTrue(itemsWithPeriod.size() > 0);
        assertTrue(itemsWithPeriod.size() < items.count(),
                itemsWithPeriod.size() + " items with a period out of " + items.count());
    }

    @Test
    @DisplayName("#101: the periods of an item never overlap (rule of #4)")
    void periodsOfAnItemDoNotOverlap() {
        loader.load(TODAY);

        for (List<Availability> periods : periodsByTitle().values()) {
            for (int i = 0; i < periods.size(); i++) {
                for (int j = i + 1; j < periods.size(); j++) {
                    Availability a = periods.get(i);
                    Availability b = periods.get(j);
                    assertFalse(CaricatoreDatiDemo.overlap(a.getStartDate(), a.getEndDate(),
                            b.getStartDate(), b.getEndDate()), a + " and " + b);
                }
            }
        }
    }

    @Test
    @DisplayName("#101: every booking falls inside a period of its item and the renter is not the owner (#14)")
    void bookingsFollowTheRulesOfTheRequest() {
        loader.load(TODAY);
        Map<String, List<Availability>> periods = periodsByTitle();

        for (Booking booking : bookings.findAll()) {
            Item item = booking.getItem();
            boolean inside = periods.getOrDefault(item.getTitle(), List.of()).stream().anyMatch(period ->
                    !booking.getStartDate().isBefore(period.getStartDate())
                            && !booking.getEndDate().isAfter(period.getEndDate()));
            assertTrue(inside, booking + " of " + item.getTitle() + " is outside its periods");
            assertNotEquals(item.getOwner().getEmail(), booking.getRenter().getEmail(), booking.toString());
        }
    }

    @Test
    @DisplayName("#101: two confirmed bookings of the same item never share a day (#14, criterion 5)")
    void confirmedBookingsDoNotOverlap() {
        loader.load(TODAY);

        Map<Long, List<Booking>> byItem = new HashMap<>();
        for (Booking booking : bookings.findAll()) {
            byItem.computeIfAbsent(booking.getItem().getId(), id -> new ArrayList<>()).add(booking);
        }
        // At least one item has two bookings, otherwise this test would prove nothing.
        assertTrue(byItem.values().stream().anyMatch(list -> list.size() > 1));
        for (List<Booking> list : byItem.values()) {
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    Booking a = list.get(i);
                    Booking b = list.get(j);
                    assertFalse(CaricatoreDatiDemo.overlap(a.getStartDate(), a.getEndDate(),
                            b.getStartDate(), b.getEndDate()), a + " and " + b);
                }
            }
        }
    }

    @Test
    @DisplayName("#101: a booking copies price and deposit of its item; total = price × days")
    void bookingAmounts() {
        loader.load(TODAY);

        for (Booking booking : bookings.findAll()) {
            Item item = booking.getItem();
            assertEquals(0, item.getPricePerDay().compareTo(booking.getPricePerDay()), booking.toString());
            assertEquals(0, item.getDeposit().compareTo(booking.getDeposit()), booking.toString());
            BigDecimal expected = booking.getPricePerDay().multiply(BigDecimal.valueOf(booking.getDays()));
            assertEquals(0, expected.compareTo(booking.getTotal()), booking.toString());
        }
    }

    @Test
    @DisplayName("#101: overlap counts both ends: 1–5 and 5–9 overlap, 1–5 and 6–9 do not")
    void overlapRule() {
        LocalDate d1 = TODAY;
        LocalDate d5 = TODAY.plusDays(4);
        LocalDate d6 = TODAY.plusDays(5);
        LocalDate d9 = TODAY.plusDays(8);

        assertTrue(CaricatoreDatiDemo.overlap(d1, d5, d5, d9));
        assertTrue(CaricatoreDatiDemo.overlap(d5, d9, d1, d5));
        assertTrue(CaricatoreDatiDemo.overlap(d1, d9, d5, d6));
        assertFalse(CaricatoreDatiDemo.overlap(d1, d5, d6, d9));
        assertFalse(CaricatoreDatiDemo.overlap(d6, d9, d1, d5));
    }

    // ---------------------------------------------------------------------------------
    // Task #140: photos of the demo items (user story #128)
    // ---------------------------------------------------------------------------------

    /**
     * How many items have photos of their own: the newest, shown first in the
     * list, which are the 25 items of «Feste ed eventi» (see the test below).
     */
    private static final int ITEMS_WITH_OWN_PHOTOS = 25;

    @Test
    @DisplayName("#140: every item has from 1 to 5 photos, in positions 0, 1, 2... (0 is the cover)")
    void everyItemHasPhotos() {
        loader.load();
        Map<Long, List<ItemPhoto>> byItem = photosByItem();
        for (Item item : items.findAll()) {
            List<ItemPhoto> ofItem = byItem.getOrDefault(item.getId(), List.of());
            assertTrue(ItemPhoto.isValidNumberOfPhotos(ofItem.size()), item + ": " + ofItem.size() + " photos");
            for (int position = 0; position < ofItem.size(); position++) {
                assertEquals(position, ofItem.get(position).getPosition(), item.toString());
            }
        }
    }

    @Test
    @DisplayName("#140: at least 5 items have a gallery of 2 to 5 photos")
    void fiveItemsHaveAGallery() {
        loader.load();
        long galleries = photosByItem().values().stream().filter(ofItem -> ofItem.size() >= 2).count();
        assertTrue(galleries >= 5, "items with a gallery: " + galleries);
    }

    @Test
    @DisplayName("#140: the 25 items shown first have their own cover, the others the cover of their category")
    void firstItemsOfTheListHaveTheirOwnPhotos() {
        loader.load();
        Map<Long, List<ItemPhoto>> byItem = photosByItem();
        // The list on opening the app: no filters, newest first.
        List<Item> list = items.findActiveByCategoryAndCity(null, null);

        // The first 25 covers: all different from each other and from every other cover.
        for (int i = 0; i < ITEMS_WITH_OWN_PHOTOS; i++) {
            byte[] cover = byItem.get(list.get(i).getId()).get(0).getData();
            for (int j = 0; j < list.size(); j++) {
                byte[] other = byItem.get(list.get(j).getId()).get(0).getData();
                assertTrue(i == j || !Arrays.equals(cover, other), list.get(i) + " and " + list.get(j));
            }
        }
        // The others: the same cover for all the items of a category.
        Map<String, byte[]> coverOfCategory = new HashMap<>();
        for (Item item : list.subList(ITEMS_WITH_OWN_PHOTOS, list.size())) {
            byte[] cover = byItem.get(item.getId()).get(0).getData();
            byte[] first = coverOfCategory.putIfAbsent(item.getCategory().getName(), cover);
            assertTrue(first == null || Arrays.equals(first, cover), item.toString());
        }
    }

    @Test
    @DisplayName("#140: every photo is a JPG with a thumbnail " + ItemPhoto.THUMBNAIL_WIDTH + " px wide, as the service makes it")
    void photosHaveThumbnails() throws IOException {
        loader.load();
        for (ItemPhoto photo : photos.findAll()) {
            assertEquals(ItemPhoto.JPEG, photo.getContentType(), photo.toString());
            BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(photo.getThumbnail()));
            assertEquals(ItemPhoto.THUMBNAIL_WIDTH, thumbnail.getWidth(), photo.toString());
        }
    }

    /** The photos grouped by the id of their item, each list sorted by position. */
    private Map<Long, List<ItemPhoto>> photosByItem() {
        Map<Long, List<ItemPhoto>> byItem = new HashMap<>();
        photos.findAll().stream()
                .sorted((a, b) -> Integer.compare(a.getPosition(), b.getPosition()))
                .forEach(photo -> byItem.computeIfAbsent(photo.getItem().getId(),
                        id -> new ArrayList<>()).add(photo));
        return byItem;
    }

    /** The periods grouped by the title of their item, each list sorted by start date. */
    private Map<String, List<Availability>> periodsByTitle() {
        Map<String, List<Availability>> byTitle = new HashMap<>();
        availabilities.findAll().stream()
                .sorted((a, b) -> a.getStartDate().compareTo(b.getStartDate()))
                .forEach(period -> byTitle.computeIfAbsent(period.getItem().getTitle(),
                        title -> new ArrayList<>()).add(period));
        return byTitle;
    }

    private static boolean between(BigDecimal value, String min, String max) {
        return value.compareTo(new BigDecimal(min)) >= 0 && value.compareTo(new BigDecimal(max)) <= 0;
    }
}
