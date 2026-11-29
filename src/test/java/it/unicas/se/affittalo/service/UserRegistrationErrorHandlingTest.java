package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.CannotCreateTransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException.Field;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * How registration reports its errors (Taiga task #66, user story #19):
 * which field is wrong, with the text the user reads, and what happens when
 * the database does not answer. Same set-up as {@code UserRegistrationServiceTest}.
 */
@DisplayName("UserRegistrationService error handling")
class UserRegistrationErrorHandlingTest {

    private static final String PASSWORD = "Secret123!";
    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private UserRepository users;
    private UserRegistrationService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        service = new UserRegistrationService(users, new BCryptPasswordEncoder(4));
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static RegistrationRequest request(String firstName, String lastName, String email,
                                               String password, City city) {
        return new RegistrationRequest(firstName, lastName, email, password, city);
    }

    /** Runs the registration and returns the refusal, failing if there is none. */
    private InvalidRegistrationDataException refusal(RegistrationRequest request) {
        return assertThrows(InvalidRegistrationDataException.class, () -> service.register(request));
    }

    // ------------------------------------------------------------------
    // Which field, which message (criteria 3, 4 and 6)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("an empty field is named, with «Campo obbligatorio» (criterion 3)")
    void emptyFieldIsNamed() {
        InvalidRegistrationDataException e;

        e = refusal(request(" ", "Rossi", "mario@example.com", PASSWORD, CASSINO));
        assertEquals(Field.FIRST_NAME, e.getField());
        assertEquals("Campo obbligatorio", e.getMessage());

        e = refusal(request("Mario", "", "mario@example.com", PASSWORD, CASSINO));
        assertEquals(Field.LAST_NAME, e.getField());

        e = refusal(request("Mario", "Rossi", null, PASSWORD, CASSINO));
        assertEquals(Field.EMAIL, e.getField());

        e = refusal(request("Mario", "Rossi", "mario@example.com", "", CASSINO));
        assertEquals(Field.PASSWORD, e.getField());

        e = refusal(request("Mario", "Rossi", "mario@example.com", PASSWORD, null));
        assertEquals(Field.CITY, e.getField());
        assertEquals("Campo obbligatorio", e.getMessage());
    }

    @Test
    @DisplayName("a malformed email: field EMAIL, «Email non valida» (criterion 4)")
    void invalidEmailMessage() {
        InvalidRegistrationDataException e = refusal(request("Mario", "Rossi", "mario@", PASSWORD, CASSINO));

        assertEquals(Field.EMAIL, e.getField());
        assertEquals("Email non valida", e.getMessage());
    }

    @Test
    @DisplayName("a short password: field PASSWORD, «Almeno 8 caratteri» (criterion 6)")
    void shortPasswordMessage() {
        InvalidRegistrationDataException e =
                refusal(request("Mario", "Rossi", "mario@example.com", "1234567", CASSINO));

        assertEquals(Field.PASSWORD, e.getField());
        assertEquals("Almeno 8 caratteri", e.getMessage());
    }

    @Test
    @DisplayName("a missing form has no field to highlight")
    void missingFormHasNoField() {
        InvalidRegistrationDataException e =
                assertThrows(InvalidRegistrationDataException.class, () -> service.register(null));

        assertNull(e.getField());
    }

    @Test
    @DisplayName("an email already used: «Email già in uso» (criterion 5)")
    void duplicateEmailMessage() {
        when(users.existsByEmail("mario@example.com")).thenReturn(true);

        EmailAlreadyRegisteredException e = assertThrows(EmailAlreadyRegisteredException.class,
                () -> service.register(request("Mario", "Rossi", "Mario@Example.com", PASSWORD, CASSINO)));

        assertEquals("Email già in uso", e.getMessage());
        assertEquals("mario@example.com", e.getEmail());
    }

    // ------------------------------------------------------------------
    // Database down (criterion 7: a message if saving fails)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("database down while checking the email: «Servizio non disponibile», nothing saved")
    void databaseDownWhileChecking() {
        when(users.existsByEmail(anyString())).thenThrow(new DataAccessResourceFailureException("Connection refused"));

        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class,
                () -> service.register(request("Mario", "Rossi", "mario@example.com", PASSWORD, CASSINO)));

        assertEquals("Servizio non disponibile, riprova più tardi", e.getMessage());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("database down while saving: «Servizio non disponibile», with the original cause")
    void databaseDownWhileSaving() {
        DataAccessResourceFailureException fromDb = new DataAccessResourceFailureException("Connection reset");
        when(users.saveAndFlush(any(User.class))).thenThrow(fromDb);

        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class,
                () -> service.register(request("Mario", "Rossi", "mario@example.com", PASSWORD, CASSINO)));

        assertEquals(fromDb, e.getCause());
    }

    @Test
    @DisplayName("no transaction can be opened: «Servizio non disponibile»")
    void noTransaction() {
        when(users.existsByEmail(anyString())).thenThrow(new CannotCreateTransactionException("no connection"));

        assertThrows(DatabaseUnavailableException.class,
                () -> service.register(request("Mario", "Rossi", "mario@example.com", PASSWORD, CASSINO)));
    }
}
