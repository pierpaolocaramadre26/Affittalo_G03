package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.ReviewException;
import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.BookingRepository;
import it.unicas.se.affittalo.repository.ReviewRepository;

/**
 * The rules of {@link ReviewService} with mock repositories (task #207, user
 * story #160). The repository returns a separate copy of the booking, as JPA
 * does: the checks must use that copy, the status saved in the database.
 *
 * <p>The whole path on a real database is in {@link ReviewServiceH2Test}.
 * The messages are literal strings, the exact words of the criteria.
 */
@DisplayName("#207 ReviewService: regole della recensione e voto medio (storia #160)")
class ReviewServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 18, 30);

    private ReviewRepository reviews;
    private BookingRepository bookings;
    private AuthService auth;
    private ReviewService service;

    private User mario;   // owner of the drill
    private User laura;   // renter
    private User anna;    // nothing to do with the booking
    private Item drill;

    @BeforeEach
    void setUp() {
        reviews = mock(ReviewRepository.class);
        bookings = mock(BookingRepository.class);
        auth = mock(AuthService.class);
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new ReviewService(reviews, bookings, auth, mock(PlatformTransactionManager.class), clock);

        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = user(1L, "Mario", cassino);
        laura = user(2L, "Laura", cassino);
        anna = user(3L, "Anna", cassino);
        drill = new Item("Trapano", null, new BigDecimal("8.50"), new BigDecimal("20.00"), mario,
                new Category("Fai da te"), cassino);
        ReflectionTestUtils.setField(drill, "id", 10L);

        when(reviews.saveAndFlush(any(Review.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Nested
    @DisplayName("review: chi scrive a chi")
    class WhoReviewsWhom {

        @Test
        @DisplayName("il noleggiatore recensisce il proprietario, con data e commento")
        void renterReviewsOwner() throws ReviewException {
            logIn(laura);
            Booking onScreen = completedInDatabase();

            Review review = service.review(onScreen, 5, "Trapano perfetto");

            assertEquals(laura, review.getAuthor());
            assertEquals(mario, review.getRecipient());
            assertEquals(5, review.getRating());
            assertEquals("Trapano perfetto", review.getComment());
            assertEquals(NOW, review.getCreatedAt());
        }

        @Test
        @DisplayName("criterio 2: il proprietario recensisce il noleggiatore")
        void ownerReviewsRenter() throws ReviewException {
            logIn(mario);
            Booking onScreen = completedInDatabase();

            Review review = service.review(onScreen, 4, null);

            assertEquals(mario, review.getAuthor());
            assertEquals(laura, review.getRecipient());
            assertNull(review.getComment());
        }

        @Test
        @DisplayName("si salva la prenotazione letta dal database, non quella sullo schermo")
        void savesWithTheBookingReadFromTheDatabase() throws ReviewException {
            logIn(laura);
            Booking onScreen = completed(100L);
            Booking inDatabase = completed(100L);
            when(bookings.findById(100L)).thenReturn(Optional.of(inDatabase));

            Review review = service.review(onScreen, 3, "");

            assertTrue(review.getBooking() == inDatabase);
        }

        @Test
        @DisplayName("un utente estraneo alla prenotazione: «Puoi recensire solo i tuoi noleggi», niente salvataggio")
        void strangerRefused() {
            logIn(anna);
            Booking onScreen = completedInDatabase();

            assertRefused(ReviewService.NOT_YOUR_RENTAL, () -> service.review(onScreen, 5, null));
            verify(reviews, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("nessuno collegato: rifiutata prima di leggere il database")
        void nobodyLoggedIn() {
            when(auth.currentUser()).thenReturn(Optional.empty());
            Booking onScreen = completedInDatabase();

            assertRefused(ReviewService.NOT_LOGGED_IN, () -> service.review(onScreen, 5, null));
            verify(bookings, never()).findById(any());
        }
    }

    @Nested
    @DisplayName("review: le regole dei criteri")
    class Rules {

        @BeforeEach
        void renterLoggedIn() {
            logIn(laura);
        }

        @Test
        @DisplayName("criterio 4: voto non scelto → «Scegli un voto da 1 a 5», il database non viene letto")
        void noRating() {
            Booking onScreen = completedInDatabase();

            assertRefused("Scegli un voto da 1 a 5", () -> service.review(onScreen, null, "Ottimo"));
            verify(bookings, never()).findById(any());
        }

        @ParameterizedTest(name = "voto {0} → «Scegli un voto da 1 a 5»")
        @ValueSource(ints = { 0, 6, -1 })
        @DisplayName("criterio 4: voto fuori da 1-5")
        void ratingOutOfRange(int rating) {
            Booking onScreen = completedInDatabase();

            assertRefused("Scegli un voto da 1 a 5", () -> service.review(onScreen, rating, null));
        }

        @ParameterizedTest(name = "voto {0} accettato")
        @ValueSource(ints = { 1, 5 })
        @DisplayName("criterio 3: i due estremi 1 e 5 vanno bene")
        void ratingLimitsAccepted(int rating) throws ReviewException {
            Booking onScreen = completedInDatabase();

            assertEquals(rating, service.review(onScreen, rating, null).getRating());
        }

        @Test
        @DisplayName("criterio 5: 501 caratteri → «Il commento supera i 500 caratteri», 500 vanno bene")
        void commentLength() throws ReviewException {
            Booking onScreen = completedInDatabase();

            assertRefused("Il commento supera i 500 caratteri", () -> service.review(onScreen, 4, "a".repeat(501)));
            assertEquals(500, service.review(onScreen, 4, "a".repeat(500)).getComment().length());
        }

        @ParameterizedTest(name = "stato {0} → «Puoi recensire solo un noleggio concluso»")
        @EnumSource(value = BookingStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("criterio 7: noleggio non concluso")
        void notConcluded(BookingStatus status) {
            Booking onScreen = completed(100L);
            Booking inDatabase = completed(100L);
            ReflectionTestUtils.setField(inDatabase, "status", status);
            when(bookings.findById(100L)).thenReturn(Optional.of(inDatabase));

            assertRefused("Puoi recensire solo un noleggio concluso", () -> service.review(onScreen, 5, null));
            verify(reviews, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("criterio 6: seconda recensione della stessa parte → «Hai già recensito questo noleggio»")
        void alreadyReviewed() {
            Booking onScreen = completedInDatabase();
            when(reviews.existsByBookingIdAndAuthorId(100L, laura.getId())).thenReturn(true);

            assertRefused("Hai già recensito questo noleggio", () -> service.review(onScreen, 5, null));
            verify(reviews, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("criterio 6: due salvataggi nello stesso momento, il vincolo UNIQUE dà lo stesso messaggio")
        void uniqueConstraintGivesSameText() {
            Booking onScreen = completedInDatabase();
            when(reviews.saveAndFlush(any(Review.class)))
                    .thenThrow(new DataIntegrityViolationException("uk_reviews_booking_author"));

            assertRefused("Hai già recensito questo noleggio", () -> service.review(onScreen, 5, null));
        }

        @Test
        @DisplayName("criterio 10: il salvataggio fallisce → DatabaseUnavailableException, nessuna «Recensione pubblicata»")
        void saveFails() {
            Booking onScreen = completedInDatabase();
            when(reviews.saveAndFlush(any(Review.class)))
                    .thenThrow(new DataAccessResourceFailureException("database down"));

            DatabaseUnavailableException error = assertThrows(DatabaseUnavailableException.class,
                    () -> service.review(onScreen, 5, null));
            assertEquals("Servizio non disponibile, riprova più tardi", error.getMessage());
        }
    }

    @Nested
    @DisplayName("canReview: il pulsante «Recensisci» (criterio 2)")
    class CanReview {

        @Test
        @DisplayName("attivo per il noleggiatore e per il proprietario di un noleggio concluso")
        void bothSidesOfACompletedBooking() {
            Booking booking = completed(100L);

            logIn(laura);
            assertTrue(service.canReview(booking));
            logIn(mario);
            assertTrue(service.canReview(booking));
        }

        @ParameterizedTest(name = "stato {0} → disattivo")
        @EnumSource(value = BookingStatus.class, names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
        @DisplayName("disattivo se il noleggio non è concluso")
        void notCompleted(BookingStatus status) {
            Booking booking = completed(100L);
            ReflectionTestUtils.setField(booking, "status", status);
            logIn(laura);

            assertFalse(service.canReview(booking));
        }

        @Test
        @DisplayName("disattivo per un estraneo, senza utente collegato o senza prenotazione")
        void strangerOrNobody() {
            Booking booking = completed(100L);

            logIn(anna);
            assertFalse(service.canReview(booking));
            when(auth.currentUser()).thenReturn(Optional.empty());
            assertFalse(service.canReview(booking));
            assertFalse(service.canReview(null));
        }

        @Test
        @DisplayName("non legge il database: si chiama per ogni riga della tabella")
        void noQuery() {
            logIn(laura);

            service.canReview(completed(100L));

            verify(bookings, never()).findById(any());
            verify(reviews, never()).existsByBookingIdAndAuthorId(any(), any());
        }
    }

    @Nested
    @DisplayName("Voto medio e elenco (criteri 8 e 9)")
    class Average {

        @ParameterizedTest(name = "media {0} → {1}")
        @CsvSource({ "4.25, 4.3", "4.24, 4.2", "4.45, 4.5", "5.0, 5.0", "3.6666666666666665, 3.7" })
        @DisplayName("averageOf arrotonda a un decimale")
        void roundedToOneDecimal(double average, String expected) {
            when(reviews.averageRating(mario.getId())).thenReturn(average);

            assertEquals(new BigDecimal(expected), service.averageOf(mario).orElseThrow());
        }

        @Test
        @DisplayName("criterio 9: senza recensioni la media è vuota e la riga è «Nessuna recensione»")
        void noReviews() {
            when(reviews.averageRating(mario.getId())).thenReturn(null);

            assertTrue(service.averageOf(mario).isEmpty());
            assertEquals("Nessuna recensione", service.ratingLineOf(mario));
        }

        @Test
        @DisplayName("criterio 8: «4,5 ★ (12 recensioni)»")
        void ratingLineOfCriterion8() {
            when(reviews.averageRating(mario.getId())).thenReturn(4.5);
            when(reviews.countByRecipientId(mario.getId())).thenReturn(12L);

            assertEquals("4,5 ★ (12 recensioni)", service.ratingLineOf(mario));
        }

        @Test
        @DisplayName("una sola recensione: «5,0 ★ (1 recensione)»")
        void oneReview() {
            assertEquals("5,0 ★ (1 recensione)", ReviewService.ratingLine(new BigDecimal("5"), 1));
        }

        @Test
        @DisplayName("reviewsOf passa l'elenco del repository, già dalla più recente")
        void reviewsOfUsesFindReceived() {
            Review review = new Review(completed(100L), laura, mario, 5, null, NOW);
            when(reviews.findReceived(mario.getId())).thenReturn(List.of(review));

            assertEquals(List.of(review), service.reviewsOf(mario));
        }

        @Test
        @DisplayName("database irraggiungibile → DatabaseUnavailableException")
        void databaseDown() {
            when(reviews.averageRating(any())).thenThrow(new DataAccessResourceFailureException("down"));
            when(reviews.findReceived(any())).thenThrow(new DataAccessResourceFailureException("down"));

            assertThrows(DatabaseUnavailableException.class, () -> service.averageOf(mario));
            assertThrows(DatabaseUnavailableException.class, () -> service.reviewsOf(mario));
        }
    }

    private void logIn(User user) {
        when(auth.currentUser()).thenReturn(Optional.of(user));
    }

    private static void assertRefused(String text, org.junit.jupiter.api.function.Executable call) {
        ReviewException error = assertThrows(ReviewException.class, call);
        assertEquals(text, error.getMessage());
    }

    private static User user(long id, String name, City city) {
        User user = new User(name, "Rossi", name.toLowerCase() + "@example.com", "hash", city);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    /** Laura's rental of Mario's drill, concluded. */
    private Booking completed(long id) {
        LocalDate start = LocalDate.of(2026, 12, 1);
        Booking booking = new Booking(drill, laura, start, start.plusDays(2));
        ReflectionTestUtils.setField(booking, "id", id);
        ReflectionTestUtils.setField(booking, "status", BookingStatus.COMPLETED);
        return booking;
    }

    /** The booking on the screen; a separate copy plays the row in the database. */
    private Booking completedInDatabase() {
        Booking onScreen = completed(100L);
        when(bookings.findById(100L)).thenReturn(Optional.of(completed(100L)));
        return onScreen;
    }
}
