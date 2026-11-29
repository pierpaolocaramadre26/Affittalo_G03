package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Unit tests: no Spring, no database. The repository is a Mockito mock, so we
 * decide what it answers and check what the service asked it to do.
 * The encoder is a real BCrypt, with the minimum strength (4) to keep the
 * tests fast: the algorithm is the same, only with fewer rounds.
 */
@DisplayName("UserRegistrationService")
class UserRegistrationServiceTest {

    private static final String PASSWORD = "Secret123!";

    /** A city object is enough here: the repository is a mock, nothing is saved. */
    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private UserRepository users;
    private PasswordEncoder encoder;
    private UserRegistrationService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = new BCryptPasswordEncoder(4);
        service = new UserRegistrationService(users, encoder);
        // By default the mock "saves" by returning the same object it received.
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static RegistrationRequest request(String email, String password) {
        return new RegistrationRequest("Mario", "Rossi", email, password, CASSINO);
    }

    // ------------------------------------------------------------------
    // Happy path
    // ------------------------------------------------------------------

    @Test
    @DisplayName("stores a BCrypt hash, never the plain password")
    void storesHashNotPassword() throws RegistrationException {
        User user = service.register(request("mario@example.com", PASSWORD));

        assertNotEquals(PASSWORD, user.getPasswordHash());
        assertTrue(user.getPasswordHash().startsWith("$2a$"), "BCrypt hashes start with $2a$");
        assertEquals(60, user.getPasswordHash().length());
        // The hash cannot be reversed, but it can be verified: this is what login will do.
        assertTrue(encoder.matches(PASSWORD, user.getPasswordHash()));
        assertTrue(!encoder.matches("WrongPassword", user.getPasswordHash()));
        verify(users).saveAndFlush(user);
    }

    @Test
    @DisplayName("the same password gives two different hashes (random salt)")
    void sameDifferentHashes() throws RegistrationException {
        User first = service.register(request("a@example.com", PASSWORD));
        User second = service.register(request("b@example.com", PASSWORD));

        assertNotEquals(first.getPasswordHash(), second.getPasswordHash());
    }

    @Test
    @DisplayName("email is trimmed and lower-cased, names are trimmed, the city is kept as chosen")
    void normalizesInput() throws RegistrationException {
        User user = service.register(new RegistrationRequest(
                "  Mario ", " Rossi ", "  Mario.Rossi@Example.COM ", PASSWORD, CASSINO));

        assertEquals("mario.rossi@example.com", user.getEmail());
        assertEquals("Mario", user.getFirstName());
        assertEquals("Rossi", user.getLastName());
        assertSame(CASSINO, user.getCity());
        verify(users).existsByEmail("mario.rossi@example.com");
    }

    // ------------------------------------------------------------------
    // Duplicate email
    // ------------------------------------------------------------------

    @Test
    @DisplayName("refuses an email that is already registered, and saves nothing")
    void duplicateEmail() {
        when(users.existsByEmail("mario@example.com")).thenReturn(true);

        assertThrows(EmailAlreadyRegisteredException.class,
                () -> service.register(request("MARIO@example.com", PASSWORD)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a UNIQUE violation at save time (two clients at once) becomes EmailAlreadyRegisteredException")
    void concurrentDuplicate() {
        // existsByEmail says "free" (default false), but meanwhile another
        // client inserted the same email: the database refuses our INSERT.
        DataIntegrityViolationException fromDb = new DataIntegrityViolationException("uk_users_email");
        when(users.saveAndFlush(any(User.class))).thenThrow(fromDb);

        EmailAlreadyRegisteredException e = assertThrows(EmailAlreadyRegisteredException.class,
                () -> service.register(request("mario@example.com", PASSWORD)));
        assertSame(fromDb, e.getCause());
    }

    // ------------------------------------------------------------------
    // Validation: nothing is saved when the input is not valid
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "email \"{0}\" is refused")
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "mario", "mario@", "@example.com", "mario@example", "ma rio@example.com", "a@b@c.it" })
    void invalidEmail(String email) {
        assertThrows(InvalidRegistrationDataException.class,
                () -> service.register(request(email, PASSWORD)));
        verify(users, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "password \"{0}\" is refused")
    @NullAndEmptySource
    @ValueSource(strings = { "1234567" }) // 7 characters: one less than the minimum
    void passwordTooShort(String password) {
        assertThrows(InvalidRegistrationDataException.class,
                () -> service.register(request("mario@example.com", password)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a password of exactly 8 characters is accepted")
    void passwordMinimumLength() throws RegistrationException {
        User user = service.register(request("mario@example.com", "12345678"));
        assertTrue(encoder.matches("12345678", user.getPasswordHash()));
    }

    @Test
    @DisplayName("a password longer than 72 bytes is refused (BCrypt limit)")
    void passwordTooLong() throws RegistrationException {
        service.register(request("ok@example.com", "a".repeat(72))); // exactly 72: fine

        assertThrows(InvalidRegistrationDataException.class,
                () -> service.register(request("mario@example.com", "a".repeat(73))));
        // 37 "è" = 37 characters but 74 bytes in UTF-8: refused as well.
        assertThrows(InvalidRegistrationDataException.class,
                () -> service.register(request("mario@example.com", "è".repeat(37))));
    }

    @Test
    @DisplayName("missing first name, last name or city are refused")
    void missingRequiredFields() {
        assertThrows(InvalidRegistrationDataException.class, () -> service.register(
                new RegistrationRequest(" ", "Rossi", "mario@example.com", PASSWORD, CASSINO)));
        assertThrows(InvalidRegistrationDataException.class, () -> service.register(
                new RegistrationRequest("Mario", null, "mario@example.com", PASSWORD, CASSINO)));
        assertThrows(InvalidRegistrationDataException.class, () -> service.register(
                new RegistrationRequest("Mario", "Rossi", "mario@example.com", PASSWORD, null)));
        assertThrows(InvalidRegistrationDataException.class, () -> service.register(null));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("toString of the request does not reveal the password")
    void requestToStringHidesPassword() {
        assertTrue(!request("mario@example.com", PASSWORD).toString().contains(PASSWORD));
    }
}
