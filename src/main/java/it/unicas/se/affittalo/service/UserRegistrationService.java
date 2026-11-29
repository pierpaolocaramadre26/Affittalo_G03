package it.unicas.se.affittalo.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException.Field;
import it.unicas.se.affittalo.error.RegistrationException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * Registers new users (Taiga task #64, user story #19).
 *
 * <p>Steps, in order: validate the form, normalize the email, refuse an email
 * that is already taken, hash the password with BCrypt, save. The plain
 * password is never stored and never leaves this method.
 *
 * <p>Every refusal says which field is wrong and carries the text the user
 * reads (user story #19, criteria 3 to 6). A database that does not answer
 * becomes {@link DatabaseUnavailableException} (task #66), so the GUI never
 * sees an exception of Spring.
 */
@Service
public class UserRegistrationService {

    /** The texts the user reads, from the acceptance criteria of user story #19. */
    static final String REQUIRED = "Campo obbligatorio";
    static final String INVALID_EMAIL = "Email non valida";
    static final String PASSWORD_TOO_SHORT = "Almeno 8 caratteri";
    static final String PASSWORD_TOO_LONG = "Password troppo lunga (massimo 72 byte)";

    /** Minimum length, as commonly recommended for user-chosen passwords. */
    public static final int MIN_PASSWORD_LENGTH = 8;

    /**
     * BCrypt only looks at the first 72 bytes of a password: longer ones are
     * refused by the encoder. Bytes, not characters: "è" takes 2 bytes in UTF-8.
     */
    public static final int MAX_PASSWORD_BYTES = 72;

    /**
     * Deliberately simple: something@something.something, no spaces. A full
     * RFC 5322 check is not worth it; the real proof that an email exists
     * would be a confirmation message, which is out of scope.
     */
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    /**
     * Constructor injection: Spring passes the repository and the encoder.
     * In the unit tests we pass a mock repository instead, without Spring.
     */
    public UserRegistrationService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates a new account.
     *
     * @param request the data typed in the registration form
     * @return the saved user, with its id
     * @throws InvalidRegistrationDataException if a field is missing or not valid
     * @throws EmailAlreadyRegisteredException  if the email is already used
     * @throws DatabaseUnavailableException     if the database does not answer
     */
    public User register(RegistrationRequest request) throws RegistrationException {
        if (request == null) {
            throw new InvalidRegistrationDataException(null, "Dati di registrazione mancanti");
        }
        String firstName = required(request.firstName(), Field.FIRST_NAME);
        String lastName = required(request.lastName(), Field.LAST_NAME);
        City city = request.city();
        if (city == null) {
            throw new InvalidRegistrationDataException(Field.CITY, REQUIRED);
        }
        String email = normalizeEmail(request.email());
        String password = request.password();
        validatePassword(password);

        // First check: gives a clear message in the normal case.
        if (emailTaken(email)) {
            throw new EmailAlreadyRegisteredException(email);
        }

        // encode() generates a random salt and returns salt + hash in a single
        // 60-character string: two users with the same password get different
        // hashes.
        String passwordHash = passwordEncoder.encode(password);
        User user = new User(firstName, lastName, email, passwordHash, city);

        try {
            // saveAndFlush sends the INSERT now, so that a UNIQUE violation
            // surfaces here and not later, outside this try.
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException raceLost) {
            // Second check: another client registered the same email between
            // our existsByEmail and our INSERT. The UNIQUE constraint caught it.
            throw new EmailAlreadyRegisteredException(email, raceLost);
        } catch (DataAccessException | TransactionException unreachable) {
            // Any other database failure: the user cannot fix it by typing.
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * {@code existsByEmail}, with a database that does not answer turned into
     * {@link DatabaseUnavailableException}.
     *
     * <p>Why {@code register} has no {@code @Transactional} (it had one in the
     * first version): with the annotation, a database that is down fails inside
     * Spring's proxy, before the method starts, and none of the {@code catch}
     * blocks here can translate the error. Each repository call has its own
     * transaction, and the race between the two calls is already covered by the
     * UNIQUE constraint and the {@code catch} of {@code saveAndFlush}.
     */
    private boolean emailTaken(String email) {
        try {
            return users.existsByEmail(email);
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * Trim + lower-case, so that " Mario@Example.com" and "mario@example.com"
     * are the same account. Locale.ROOT avoids surprises with locale-specific
     * rules (e.g. the Turkish dotless i).
     */
    static String normalizeEmail(String email) throws InvalidRegistrationDataException {
        String normalized = required(email, Field.EMAIL).toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !EMAIL.matcher(normalized).matches()) {
            throw new InvalidRegistrationDataException(Field.EMAIL, INVALID_EMAIL);
        }
        return normalized;
    }

    private static void validatePassword(String password) throws InvalidRegistrationDataException {
        // The password is NOT trimmed: spaces are legitimate characters.
        if (password == null || password.isEmpty()) {
            throw new InvalidRegistrationDataException(Field.PASSWORD, REQUIRED);
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidRegistrationDataException(Field.PASSWORD, PASSWORD_TOO_SHORT);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidRegistrationDataException(Field.PASSWORD, PASSWORD_TOO_LONG);
        }
    }

    /** Returns the trimmed value, or fails if it is null or blank. */
    private static String required(String value, Field field) throws InvalidRegistrationDataException {
        if (value == null || value.isBlank()) {
            throw new InvalidRegistrationDataException(field, REQUIRED);
        }
        return value.trim();
    }
}
