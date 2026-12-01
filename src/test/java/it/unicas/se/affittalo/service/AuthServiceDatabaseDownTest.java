package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.CannotCreateTransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Login when the database stops answering after startup (Taiga task #79,
 * user story #75 criterion 6). The repository is a Mockito mock that throws
 * the exceptions Spring throws when MySQL is down.
 */
@DisplayName("AuthService with the database down")
class AuthServiceDatabaseDownTest {

    private static final String EMAIL = "mario@example.com";
    private static final String PASSWORD = "Secret123!";

    private UserRepository users;
    private AuthService auth;
    private User mario;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        // Strength 4: the fastest BCrypt, enough for a test.
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        auth = new AuthService(users, encoder);
        City cassino = new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));
        mario = new User("Mario", "Rossi", EMAIL, encoder.encode(PASSWORD), cassino);
    }

    @Test
    @DisplayName("no connection gives «Servizio non disponibile, riprova più tardi»")
    void noConnectionGivesTheUserMessage() {
        // What Spring throws when it cannot even open the transaction.
        when(users.findByEmail(EMAIL)).thenThrow(new CannotCreateTransactionException("Connection refused"));

        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class,
                () -> auth.login(EMAIL, PASSWORD));

        assertEquals("Servizio non disponibile, riprova più tardi", e.getMessage());
        assertFalse(auth.isLoggedIn());
    }

    @Test
    @DisplayName("a query that fails half-way gives the same message")
    void failedQueryGivesTheSameMessage() {
        when(users.findByEmail(EMAIL)).thenThrow(new DataAccessResourceFailureException("Communications link failure"));

        assertThrows(DatabaseUnavailableException.class, () -> auth.login(EMAIL, PASSWORD));
    }

    @Test
    @DisplayName("once the database is back, pressing «Accedi» again works")
    void retryWorksWhenTheDatabaseIsBack() throws Exception {
        // First call: database down. Second call: database back.
        when(users.findByEmail(EMAIL))
                .thenThrow(new CannotCreateTransactionException("Connection refused"))
                .thenReturn(Optional.of(mario));

        assertThrows(DatabaseUnavailableException.class, () -> auth.login(EMAIL, PASSWORD));

        // The service kept no broken state: the same object logs in at the second try.
        assertSame(mario, auth.login(EMAIL, PASSWORD));
        assertSame(mario, auth.currentUser().orElseThrow());
    }
}
