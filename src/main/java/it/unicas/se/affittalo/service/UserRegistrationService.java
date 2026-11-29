package it.unicas.se.affittalo.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.error.EmailAlreadyRegisteredException;
import it.unicas.se.affittalo.error.InvalidRegistrationDataException;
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
 */
@Service
public class UserRegistrationService {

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
     */
    @Transactional
    public User register(RegistrationRequest request) throws RegistrationException {
        if (request == null) {
            throw new InvalidRegistrationDataException("registration data is missing");
        }
        String firstName = required(request.firstName(), "first name");
        String lastName = required(request.lastName(), "last name");
        City city = request.city();
        if (city == null) {
            throw new InvalidRegistrationDataException("city is required");
        }
        String email = normalizeEmail(request.email());
        String password = request.password();
        validatePassword(password);

        // First check: gives a clear message in the normal case.
        if (users.existsByEmail(email)) {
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
        }
    }

    /**
     * Trim + lower-case, so that " Mario@Example.com" and "mario@example.com"
     * are the same account. Locale.ROOT avoids surprises with locale-specific
     * rules (e.g. the Turkish dotless i).
     */
    static String normalizeEmail(String email) throws InvalidRegistrationDataException {
        String normalized = required(email, "email").toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !EMAIL.matcher(normalized).matches()) {
            throw new InvalidRegistrationDataException("email is not valid: " + normalized);
        }
        return normalized;
    }

    private static void validatePassword(String password) throws InvalidRegistrationDataException {
        // The password is NOT trimmed: spaces are legitimate characters.
        if (password == null || password.isEmpty()) {
            throw new InvalidRegistrationDataException("password is required");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidRegistrationDataException(
                    "password must be at least " + MIN_PASSWORD_LENGTH + " characters long");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidRegistrationDataException("password is too long");
        }
    }

    /** Returns the trimmed value, or fails if it is null or blank. */
    private static String required(String value, String fieldName) throws InvalidRegistrationDataException {
        if (value == null || value.isBlank()) {
            throw new InvalidRegistrationDataException(fieldName + " is required");
        }
        return value.trim();
    }
}
