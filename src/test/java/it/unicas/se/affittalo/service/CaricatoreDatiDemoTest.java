package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * <p>The test marked #222 checks the profile photos of the demo users.
 *
 * <p>The tests marked #168 (user story #162, criterion 7) check the requests
 * in waiting, the rentals already started or concluded and the chats between
 * demo users. They load with a fixed moment, {@link #NOW}, so the expected
 * times of the messages do not depend on the clock either.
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

    /** The moment passed to {@code load(LocalDateTime)}: messages are sent «minuti fa» before it. */
    private static final LocalDateTime NOW = TODAY.atTime(10, 30);

    /** The demo user of the README, owner of many items. */
    private static final String DEMO_USER = "mario.rossi@example.com";

    @Autowired private CaricatoreDatiDemo loader;
    @Autowired private CityRepository cities;
    @Autowired private CategoryRepository categories;
    @Autowired private UserRepository users;
    @Autowired private ItemRepository items;
    @Autowired private AvailabilityRepository availabilities;
    @Autowired private BookingRepository bookings;
    @Autowired private ItemPhotoRepository photos;
    @Autowired private MessageRepository messages;
    @Autowired private ReviewRepository reviews;
    @Autowired private PasswordEncoder encoder;

    @BeforeEach
    void emptyDatabase() {
        // Messages first: they point to the users (task #168).
        // Then bookings, periods and photos: they point to the items (foreign keys).
        //Prima le recensioni: puntano alle prenotazioni e agli utenti
        reviews.deleteAllInBatch();
        messages.deleteAllInBatch();
        bookings.deleteAllInBatch();
        photos.deleteAllInBatch();
        availabilities.deleteAllInBatch();
        items.deleteAllInBatch();
        users.deleteAllInBatch();
        categories.deleteAllInBatch();
        cities.deleteAllInBatch();
    }

    @Test
    @DisplayName("an empty database gets at least 200 items, 8 categories, 11 users (10 + the administrator), 50 cities, in under 10 s")
    void loadsTheRequiredQuantities() {
        long start = System.nanoTime();
        assertTrue(loader.load());
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        assertTrue(items.count() >= 200, "items: " + items.count());
        assertEquals(8, categories.count());
        assertEquals(11, users.count());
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
        long messageCount = messages.count();

        assertFalse(loader.load());

        assertEquals(messageCount, messages.count());
        assertEquals(photoCount, photos.count());
        assertEquals(itemCount, items.count());
        assertEquals(periodCount, availabilities.count());
        assertEquals(bookingCount, bookings.count());
        assertEquals(8, categories.count());
        assertEquals(11, users.count());
        assertEquals(50, cities.count());
    }

    @Test
    @DisplayName("task #210: admin@example.com is the only administrator of the demo data")
    void onlyAdministrator() {
        loader.load();

        List<String> administrators = users.findAll().stream()
                .filter(User::isAdministrator)
                .map(User::getEmail)
                .toList();
        assertEquals(List.of("admin@example.com"), administrators);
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
    @DisplayName("#101: periods and at least 5 confirmed bookings are loaded; only PENDING, CONFIRMED, COMPLETED (#168)")
    void loadsPeriodsAndConfirmedBookings() {
        assertTrue(loader.load(TODAY));

        assertTrue(availabilities.count() > 0, "no periods");
        assertTrue(bookings.countByStatus(BookingStatus.CONFIRMED) >= 5,
                "confirmed bookings: " + bookings.countByStatus(BookingStatus.CONFIRMED));
        Set<BookingStatus> allowed = Set.of(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.COMPLETED);
        for (Booking booking : bookings.findAll()) {
            assertTrue(allowed.contains(booking.getStatus()), booking.toString());
        }
    }

    @Test
    @DisplayName("#101: dates are counted from the day of the load (\"+0\" = today); the past only for rentals (#168)")
    void datesAreRelativeToToday() {
        loader.load(TODAY);

        // First line of disponibilita.csv: "Trapano a percussione Bosch;+0;+20".
        Availability first = periodsByTitle().get("Trapano a percussione Bosch").get(0);
        assertEquals(TODAY, first.getStartDate());
        assertEquals(TODAY.plusDays(20), first.getEndDate());

        // Task #168: a period starts in the past only to hold a rental that
        // already started or is concluded, booked when the period was open.
        Set<Long> itemsWithPastRental = new HashSet<>();
        for (Booking booking : bookings.findAll()) {
            if (booking.getStartDate().isBefore(TODAY)) {
                assertTrue(booking.getStatus() == BookingStatus.CONFIRMED
                        || booking.getStatus() == BookingStatus.COMPLETED, booking.toString());
                itemsWithPastRental.add(booking.getItem().getId());
            }
        }
        for (Availability period : availabilities.findAll()) {
            if (period.getStartDate().isBefore(TODAY)) {
                assertTrue(itemsWithPastRental.contains(period.getItem().getId()), period.toString());
            }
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
            boolean inside = false;
            for (Availability period : periods.getOrDefault(item.getTitle(), List.of())) {
                if (!booking.getStartDate().isBefore(period.getStartDate())
                        && !booking.getEndDate().isAfter(period.getEndDate())) {
                    inside = true;
                }
            }
            assertTrue(inside, booking + " of " + item.getTitle() + " is outside its periods");
            assertNotEquals(item.getOwner().getEmail(), booking.getRenter().getEmail(), booking.toString());
        }
    }

    @Test
    @DisplayName("#101: two confirmed or concluded bookings of the same item never share a day (#14, criterion 5)")
    void confirmedBookingsDoNotOverlap() {
        loader.load(TODAY);

        Map<Long, List<Booking>> byItem = new HashMap<>();
        for (Booking booking : bookings.findAll()) {
            // Requests in waiting may share days with each other, as in the app (#168).
            if (booking.getStatus() == BookingStatus.PENDING) {
                continue;
            }
            byItem.computeIfAbsent(booking.getItem().getId(), id -> new ArrayList<>()).add(booking);
        }
        // At least one item has two bookings, otherwise this test would prove nothing.
        boolean twoOnTheSameItem = false;
        for (List<Booking> list : byItem.values()) {
            if (list.size() > 1) {
                twoOnTheSameItem = true;
            }
        }
        assertTrue(twoOnTheSameItem, "no item has two bookings");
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
    // Task #168: requests in waiting, rentals started or concluded, messages (user story #162, criterion 7)
    // ---------------------------------------------------------------------------------

    @Test
    @DisplayName("#168: some requests «In attesa», some confirmed rentals already started, some «Concluse»")
    void loadsRequestsStartedAndConcludedRentals() {
        loader.load(NOW);

        int pending = 0;
        int started = 0;
        int concluded = 0;
        for (Booking booking : bookings.findAll()) {
            if (booking.getStatus() == BookingStatus.PENDING) {
                pending++;
            } else if (booking.getStatus() == BookingStatus.CONFIRMED && booking.getStartDate().isBefore(TODAY)) {
                started++;
            } else if (booking.getStatus() == BookingStatus.COMPLETED) {
                concluded++;
            }
        }

        assertTrue(pending >= 3, "requests in waiting: " + pending);
        assertTrue(started >= 2, "confirmed rentals already started: " + started);
        assertTrue(concluded >= 2, "concluded rentals: " + concluded);
        assertEquals("In attesa", BookingStatus.PENDING.getLabel());
        assertEquals("Conclusa", BookingStatus.COMPLETED.getLabel());
    }

    @Test
    @DisplayName("#168: a request in waiting starts today or later, is not paid and is not on confirmed days")
    void requestsInWaitingFollowTheRulesOfTheRequest() {
        loader.load(NOW);

        List<Booking> all = bookings.findAll();
        for (Booking request : all) {
            if (request.getStatus() != BookingStatus.PENDING) {
                continue;
            }
            assertFalse(request.getStartDate().isBefore(TODAY), "starts in the past: " + request);
            assertFalse(request.isPaid(), "paid: " + request);
            for (Booking other : all) {
                if (other.getStatus() == BookingStatus.CONFIRMED
                        && other.getItem().getId().equals(request.getItem().getId())) {
                    assertFalse(CaricatoreDatiDemo.overlap(request.getStartDate(), request.getEndDate(),
                            other.getStartDate(), other.getEndDate()), request + " and " + other);
                }
            }
        }
    }

    @Test
    @DisplayName("#168: a concluded rental ended before today and was paid")
    void concludedRentalsAreOverAndPaid() {
        loader.load(NOW);

        for (Booking booking : bookings.findAll()) {
            if (booking.getStatus() == BookingStatus.COMPLETED) {
                assertTrue(booking.getEndDate().isBefore(TODAY), booking.toString());
                assertTrue(booking.isPaid(), booking.toString());
            }
        }
    }

    @Test
    @DisplayName("#168: the demo user sees requests received «In attesa» and chats with other users")
    void demoUserSeesReceivedRequestsAndChats() {
        loader.load(NOW);
        User demo = users.findByEmail(DEMO_USER).orElseThrow();

        // The tab «Richieste ricevute» (task #176) reads this query.
        List<Booking> received = bookings.findByItemOwnerIdOrderByRequestedAtDesc(demo.getId());
        boolean requestInWaiting = false;
        for (Booking booking : received) {
            if (booking.getStatus() == BookingStatus.PENDING) {
                requestInWaiting = true;
            }
        }
        assertTrue(requestInWaiting, "no request in waiting for " + DEMO_USER);

        // The other users the demo user has a chat with.
        Set<Long> partners = new HashSet<>();
        for (Message message : messages.findAll()) {
            if (message.getSender().getId().equals(demo.getId())) {
                partners.add(message.getRecipient().getId());
            } else if (message.getRecipient().getId().equals(demo.getId())) {
                partners.add(message.getSender().getId());
            }
        }
        assertTrue(partners.size() >= 2, "chats of " + DEMO_USER + ": " + partners.size());
        for (Long partner : partners) {
            assertFalse(messages.findChat(demo.getId(), partner).isEmpty());
        }
    }

    @Test
    @DisplayName("#168: 2 or 3 chats between demo users, every message sent before the load")
    void twoOrThreeChats() {
        loader.load(NOW);

        Set<String> pairs = new HashSet<>();
        for (Message message : messages.findAll()) {
            long a = Math.min(message.getSender().getId(), message.getRecipient().getId());
            long b = Math.max(message.getSender().getId(), message.getRecipient().getId());
            assertNotEquals(a, b, message.toString());
            pairs.add(a + "-" + b);
            assertFalse(message.getSentAt().isAfter(NOW), message.toString());
        }
        assertTrue(pairs.size() >= 2 && pairs.size() <= 3, "chats: " + pairs.size());
    }

    @Test
    @DisplayName("#168: a message is sent «minuti fa» minutes before the load; a chat opens with the text of #152")
    void sendingTimeIsCountedBackFromTheLoad() {
        loader.load(NOW);
        User sara = users.findByEmail("sara.ricci@example.com").orElseThrow();
        User mario = users.findByEmail(DEMO_USER).orElseThrow();

        // First line of messaggi.csv: Sara writes to Mario 1500 minutes before the load.
        List<Message> chat = messages.findChat(sara.getId(), mario.getId());
        Message first = chat.get(0);
        assertEquals(NOW.minusMinutes(1500), first.getSentAt());
        assertEquals(sara.getId(), first.getSender().getId());
        Item drill = null;
        for (Item item : items.findAll()) {
            if (item.getTitle().equals("Trapano a percussione Bosch")) {
                drill = item;
            }
        }
        assertNotNull(drill, "«Trapano a percussione Bosch» is not in the demo data");
        // Criterion 5 of #152: the text already in the field when the chat is opened from a listing.
        assertEquals(MessageService.firstTextFor(drill), first.getText());
    }

    @Test
    @DisplayName("#168: a message is read once its recipient wrote after it; the last ones are still unread")
    void readWhenAnswered() {
        loader.load(NOW);
        List<Message> all = messages.findAll();

        for (Message message : all) {
            // Answered: a later message goes the other way, from the recipient to the sender.
            boolean answered = false;
            for (Message other : all) {
                if (other.getSender().getId().equals(message.getRecipient().getId())
                        && other.getRecipient().getId().equals(message.getSender().getId())
                        && other.getSentAt().isAfter(message.getSentAt())) {
                    answered = true;
                }
            }
            assertEquals(answered, message.isRead(), message.toString());
        }
        // The demo user has something new to read.
        boolean somethingNew = false;
        for (Message message : all) {
            if (!message.isRead() && message.getRecipient().getEmail().equals(DEMO_USER)) {
                somethingNew = true;
            }
        }
        assertTrue(somethingNew, "no unread message for " + DEMO_USER);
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
        int galleries = 0;
        for (List<ItemPhoto> ofItem : photosByItem().values()) {
            if (ofItem.size() >= 2) {
                galleries++;
            }
        }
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

    @Test
    @DisplayName("#222: the 10 users have a profile photo " + ItemPhoto.THUMBNAIL_WIDTH + " px wide, the administrator none")
    void usersHaveAProfilePhoto() throws IOException {
        loader.load();
        int withPhoto = 0;
        for (User user : users.findAll()) {
            if (user.isAdministrator()) {
                assertNull(user.getProfilePhoto(), "the administrator has no photo");
            } else {
                assertNotNull(user.getProfilePhoto(), user.toString());
                // Only the reduced copy, as AuthService.changeProfilePhoto saves it.
                BufferedImage photo = ImageIO.read(new ByteArrayInputStream(user.getProfilePhoto()));
                assertNotNull(photo, user + ": not a readable image");
                assertEquals(ItemPhoto.THUMBNAIL_WIDTH, photo.getWidth(), user.toString());
                withPhoto++;
            }
        }
        assertEquals(10, withPhoto);
    }

    //Le recensioni dei dati dimostrativi rispettano le regole di ReviewService
    @Test
    @DisplayName("recensioni: su noleggi conclusi, tra le due parti, e alcuni profili ne hanno già varie")
    void reviewsOnConcludedRentals() {
        loader.load(NOW);
        List<Review> all = reviews.findAll();
        assertTrue(all.size() >= 10, "reviews: " + all.size());

        //Una recensione per autore e noleggio
        Set<String> pairs = new HashSet<>();
        for (Review review : all) {
            Booking booking = review.getBooking();
            assertEquals(BookingStatus.COMPLETED, booking.getStatus(), review.toString());
            assertTrue(review.getCreatedAt().isBefore(NOW), review.toString());
            Long renter = booking.getRenter().getId();
            Long owner = booking.getItem().getOwner().getId();
            Long author = review.getAuthor().getId();
            Long recipient = review.getRecipient().getId();
            //Autore e destinatario sono le due parti del noleggio
            boolean renterToOwner = author.equals(renter) && recipient.equals(owner);
            boolean ownerToRenter = author.equals(owner) && recipient.equals(renter);
            assertTrue(renterToOwner || ownerToRenter, review.toString());
            assertTrue(pairs.add(booking.getId() + "|" + author), review.toString());
        }

        //Aprendo il profilo di Laura si vedono già varie recensioni e il voto medio
        User laura = users.findByEmail("laura.bianchi@example.com").orElseThrow();
        assertTrue(reviews.countByRecipientId(laura.getId()) >= 3);
        assertNotNull(reviews.averageRating(laura.getId()));

        //I tre noleggi conclusi da recensire in demo restano senza recensioni
        for (Review review : all) {
            String title = review.getBooking().getItem().getTitle();
            assertFalse(title.equals("E-reader Kindle Paperwhite") || title.equals("Drone DJI Mini 3")
                    || title.equals("Avvitatore a batteria Makita 18V"), review.toString());
        }
    }

    /** The photos grouped by the id of their item, each list sorted by position. */
    private Map<Long, List<ItemPhoto>> photosByItem() {
        Map<Long, List<ItemPhoto>> byItem = new HashMap<>();
        List<ItemPhoto> sorted = new ArrayList<>(photos.findAll());
        sorted.sort((a, b) -> Integer.compare(a.getPosition(), b.getPosition()));
        for (ItemPhoto photo : sorted) {
            byItem.computeIfAbsent(photo.getItem().getId(), id -> new ArrayList<>()).add(photo);
        }
        return byItem;
    }

    /** The periods grouped by the title of their item, each list sorted by start date. */
    private Map<String, List<Availability>> periodsByTitle() {
        Map<String, List<Availability>> byTitle = new HashMap<>();
        List<Availability> sorted = new ArrayList<>(availabilities.findAll());
        sorted.sort((a, b) -> a.getStartDate().compareTo(b.getStartDate()));
        for (Availability period : sorted) {
            byTitle.computeIfAbsent(period.getItem().getTitle(), title -> new ArrayList<>()).add(period);
        }
        return byTitle;
    }

    private static boolean between(BigDecimal value, String min, String max) {
        return value.compareTo(new BigDecimal(min)) >= 0 && value.compareTo(new BigDecimal(max)) <= 0;
    }
}
