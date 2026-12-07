package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.CannotCreateTransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidCredentialsException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Unit tests of the login (Taiga task #78, user story #75).
 *
 * <p><b>What "unit" means here:</b> no Spring and no database. Only the class
 * {@link AuthService} is real. The {@link UserRepository} is a Mockito mock: a
 * fake object that answers what each test tells it to answer, and remembers
 * which methods were called. So each test decides which users "exist", and can
 * also simulate a database that is down.
 *
 * <p><b>The encoder is a real BCrypt</b>, with the minimum strength (4) instead
 * of the default (10), as in {@code UserRegistrationServiceTest}: the algorithm
 * is the same, only with fewer rounds, so the tests stay fast.
 *
 * <p><b>Structure of every test</b> (the "Arrange, Act, Assert" pattern):
 * <ol>
 *   <li>Arrange: prepare the situation (most of it is already done in {@link #setUp()});</li>
 *   <li>Act: call the method under test, usually {@code login(email, password)};</li>
 *   <li>Assert: check the result, the message, and who is logged in.</li>
 * </ol>
 *
 * <p>Which acceptance criteria of story #75 are covered: 2 (same message for
 * wrong credentials), 6 (database down), and the service side of 4 (logout)
 * and 5 (nobody logged in). Criteria 1 and 3 are about the screens (task #76).
 */
@DisplayName("AuthService")
class AuthServiceTest {

    private static final String EMAIL = "mario@example.com";
    private static final String PASSWORD = "Secret123!";

    /**
     * The exact text of criterion 2 of story #75. It is written here in full,
     * not read from {@code InvalidCredentialsException.MESSAGE}: if someone
     * changed the message in the code, these tests would notice.
     */
    private static final String WRONG_CREDENTIALS = "Email o password errate";

    /** A city object is enough: the repository is a mock, nothing is saved. */
    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private UserRepository users;
    private PasswordEncoder encoder;
    private AuthService service;

    /** The only registered user, saved with the BCrypt hash of PASSWORD, as registration does. */
    private User mario;

    /**
     * Runs before every test (JUnit's {@code @BeforeEach}), so each test starts
     * from the same clean situation: a new service, nobody logged in, and one
     * registered user, Mario.
     */
    @BeforeEach
    void setUp() {
        // The fake repository: it knows nothing until we tell it what to answer.
        users = mock(UserRepository.class);

        // A spy is a real BCrypt that also records its calls: we use it in the
        // test that checks BCrypt runs even for an unknown email.
        encoder = spy(new BCryptPasswordEncoder(4));

        // The class under test, created by hand: the same constructor Spring uses.
        service = new AuthService(users, encoder);

        // Mario is stored with a hash, never with the plain password, exactly as
        // UserRegistrationService saves him.
        mario = new User("Mario", "Rossi", EMAIL, encoder.encode(PASSWORD), CASSINO);

        // "If someone looks for mario@example.com, return Mario."
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(mario));

        // Any other email: no user. Mockito already answers Optional.empty() for
        // methods that return an Optional, so nothing else needs to be set up.
    }

    // ------------------------------------------------------------------
    // Correct login (task #77: "right credentials return the user")
    // ------------------------------------------------------------------

    /**
     * The normal case: the right email and the right password.
     * We expect the service to return Mario and to remember him as logged in,
     * because the screens will ask the service who is logged in.
     */
    @Test
    @DisplayName("right email and password: returns the user and logs them in")
    void correctLogin() throws InvalidCredentialsException {
        // Act
        User logged = service.login(EMAIL, PASSWORD);

        // Assert: assertSame checks it is exactly the same object the repository returned.
        assertSame(mario, logged);
        assertTrue(service.isLoggedIn());
        assertEquals(Optional.of(mario), service.currentUser());
    }

    /**
     * Registration saves the email trimmed and in lower case, so the login
     * must do the same: " Mario@Example.COM " must find "mario@example.com".
     * {@code verify} checks that the repository was asked for the clean email.
     */
    @Test
    @DisplayName("the email is matched as at registration: spaces and capitals do not matter")
    void emailIsNormalized() throws InvalidCredentialsException {
        User logged = service.login("  Mario@Example.COM ", PASSWORD);

        assertSame(mario, logged);
        verify(users).findByEmail(EMAIL);
    }

    // ------------------------------------------------------------------
    // Wrong credentials (criterion 2)
    // ------------------------------------------------------------------

    /**
     * The email exists but the password is wrong.
     * {@code assertThrows} runs the lambda, fails the test if no exception is
     * thrown, and returns the exception so that we can check its message.
     * Nobody must be logged in afterwards.
     */
    @Test
    @DisplayName("wrong password: «Email o password errate», nobody logged in")
    void wrongPassword() {
        InvalidCredentialsException e = assertThrows(InvalidCredentialsException.class,
                () -> service.login(EMAIL, "WrongPass1!"));

        assertEquals(WRONG_CREDENTIALS, e.getMessage());
        assertFalse(service.isLoggedIn());
    }

    /**
     * The email is not registered: the mock returns Optional.empty().
     * Same checks as the wrong password: same exception, same message.
     */
    @Test
    @DisplayName("unknown email: «Email o password errate», nobody logged in")
    void unknownEmail() {
        InvalidCredentialsException e = assertThrows(InvalidCredentialsException.class,
                () -> service.login("nobody@example.com", PASSWORD));

        assertEquals(WRONG_CREDENTIALS, e.getMessage());
        assertFalse(service.isLoggedIn());
    }

    /**
     * The heart of criterion 2: the two errors must look identical, so that
     * nobody can find out whether an email is registered. We produce both
     * errors and compare them: same message and same exception class, so the
     * screen has no way to tell them apart.
     */
    @Test
    @DisplayName("wrong password and unknown email give the same message: nothing tells which one")
    void sameMessageForBothErrors() {
        InvalidCredentialsException wrongPassword = assertThrows(InvalidCredentialsException.class,
                () -> service.login(EMAIL, "WrongPass1!"));
        InvalidCredentialsException unknownEmail = assertThrows(InvalidCredentialsException.class,
                () -> service.login("nobody@example.com", PASSWORD));

        assertEquals(wrongPassword.getMessage(), unknownEmail.getMessage());
        assertEquals(wrongPassword.getClass(), unknownEmail.getClass());
        assertEquals(WRONG_CREDENTIALS, unknownEmail.getMessage());
    }

    /**
     * The same message is not enough if the answer arrives at a different
     * speed. BCrypt is slow on purpose (about 0.1 s with the real strength): if
     * an unknown email were refused at once, measuring the time would reveal it.
     * AuthService therefore compares the password with a dummy hash. Here we
     * check, thanks to the spy, that {@code matches} is called once anyway.
     */
    @Test
    @DisplayName("unknown email: BCrypt still runs once, so the answer takes the same time")
    void unknownEmailStillChecksAPassword() {
        clearInvocations(encoder); // forget the encode() calls made in setUp and in the constructor

        assertThrows(InvalidCredentialsException.class, () -> service.login("nobody@example.com", PASSWORD));

        verify(encoder).matches(eq(PASSWORD), anyString());
    }

    /**
     * A parameterized test: the same method runs once for each value.
     * {@code @NullAndEmptySource} gives null and "", {@code @ValueSource} adds
     * a string of spaces. In all three cases: the same message as a wrong
     * password, and the database is not even asked ({@code never()}).
     */
    @ParameterizedTest(name = "email = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    @DisplayName("empty email: same message, the database is not even asked")
    void emptyEmail(String email) {
        InvalidCredentialsException e = assertThrows(InvalidCredentialsException.class,
                () -> service.login(email, PASSWORD));

        assertEquals(WRONG_CREDENTIALS, e.getMessage());
        verify(users, never()).findByEmail(anyString());
    }

    /** As {@link #emptyEmail}, but with the password left empty. */
    @ParameterizedTest(name = "password = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    @DisplayName("empty password: same message, the database is not even asked")
    void emptyPassword(String password) {
        InvalidCredentialsException e = assertThrows(InvalidCredentialsException.class,
                () -> service.login(EMAIL, password));

        assertEquals(WRONG_CREDENTIALS, e.getMessage());
        verify(users, never()).findByEmail(anyString());
    }

    /**
     * BCrypt accepts at most 72 bytes and throws an exception for longer
     * passwords. Registration refuses them, so no account can have one: the
     * login must answer with the usual message, not crash.
     */
    @Test
    @DisplayName("a password longer than 72 bytes: same message, not a BCrypt crash")
    void tooLongPassword() {
        String tooLong = "a".repeat(UserRegistrationService.MAX_PASSWORD_BYTES + 1);

        InvalidCredentialsException e = assertThrows(InvalidCredentialsException.class,
                () -> service.login(EMAIL, tooLong));

        assertEquals(WRONG_CREDENTIALS, e.getMessage());
    }

    /**
     * Mario is logged in, then someone types a wrong password: the failed
     * attempt must not log Mario out, nor log anyone else in.
     */
    @Test
    @DisplayName("a failed login after a successful one does not change who is logged in")
    void failedLoginKeepsCurrentUser() throws InvalidCredentialsException {
        service.login(EMAIL, PASSWORD);

        assertThrows(InvalidCredentialsException.class, () -> service.login(EMAIL, "WrongPass1!"));

        assertEquals(Optional.of(mario), service.currentUser());
    }

    // ------------------------------------------------------------------
    // Database down (criterion 6)
    // ------------------------------------------------------------------

    /**
     * We simulate MySQL switched off: the mock throws the exception Spring
     * throws when the connection is refused. The service must turn it into
     * {@link DatabaseUnavailableException} with the exact text of criterion 6,
     * and keep the original error as the cause, so the developer can still see
     * what really happened in the stack trace.
     */
    @Test
    @DisplayName("database down: «Servizio non disponibile, riprova più tardi», with the original cause")
    void databaseDown() {
        // Arrange: any search by email fails as if the database were off.
        DataAccessResourceFailureException fromDb = new DataAccessResourceFailureException("Connection refused");
        when(users.findByEmail(anyString())).thenThrow(fromDb);

        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class,
                () -> service.login(EMAIL, PASSWORD));

        assertEquals("Servizio non disponibile, riprova più tardi", e.getMessage());
        assertSame(fromDb, e.getCause());
        assertFalse(service.isLoggedIn());
    }

    /**
     * The other way a database can be down: Spring cannot even open a
     * transaction. This is a different exception class
     * ({@code CannotCreateTransactionException}), and it must give the same result.
     */
    @Test
    @DisplayName("no transaction can be opened: «Servizio non disponibile»")
    void noTransaction() {
        when(users.findByEmail(anyString())).thenThrow(new CannotCreateTransactionException("no connection"));

        assertThrows(DatabaseUnavailableException.class, () -> service.login(EMAIL, PASSWORD));
    }

    // ------------------------------------------------------------------
    // Logout, initial state and sign-in after registration
    // ------------------------------------------------------------------

    /**
     * The «Esci» button calls {@code logout()} (criterion 4): afterwards nobody
     * is logged in, so the GUI can go back to the login screen.
     */
    @Test
    @DisplayName("«Esci» forgets the user (criterion 4)")
    void logout() throws InvalidCredentialsException {
        service.login(EMAIL, PASSWORD);

        service.logout();

        assertFalse(service.isLoggedIn());
        assertTrue(service.currentUser().isEmpty());
    }

    /**
     * When the app starts nobody is logged in: {@code isLoggedIn()} is false.
     * «Pubblica annuncio» stays enabled, and this is the value the GUI uses to
     * open the invitation to log in or to register instead of the form
     * (criterion 5, changed by user story #145).
     */
    @Test
    @DisplayName("nobody is logged in before the first login (criterion 5)")
    void nobodyLoggedInAtStart() {
        assertFalse(service.isLoggedIn());
        assertTrue(service.currentUser().isEmpty());
    }

    /**
     * Right after registration the user enters the app already logged in,
     * without typing the password again (story #19, criterion 9): the
     * registration screen calls {@code signIn(user)}.
     */
    @Test
    @DisplayName("right after registration the user is logged in without typing the password again")
    void signInAfterRegistration() {
        service.signIn(mario);

        assertTrue(service.isLoggedIn());
        assertEquals(Optional.of(mario), service.currentUser());
    }

    /** {@code signIn(null)} would be a programming error: the service refuses it at once. */
    @Test
    @DisplayName("signIn(null) is refused")
    void signInNullRefused() {
        assertThrows(IllegalArgumentException.class, () -> service.signIn(null));
    }
}
