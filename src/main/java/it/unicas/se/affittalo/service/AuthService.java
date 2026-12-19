package it.unicas.se.affittalo.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidCredentialsException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;
import it.unicas.se.affittalo.service.PhotoFiles.CheckedPhoto;

/**
 * Logs users in and out, and remembers who is logged in (Taiga task #77,
 * user story #75). The project sheet calls it the "Auth" service.
 *
 * <p>It checks the password against the BCrypt hash saved by
 * {@link UserRegistrationService}, using the same {@link PasswordEncoder} bean
 * (see {@code PasswordConfig}): a hash made by one encoder is verified by the same one.
 *
 * <p>A desktop application has one user at a time, and Spring creates one
 * single instance of this service (a singleton): so the logged-in user can live
 * in a field of the service, and every screen asks here.
 */
@Service
public class AuthService {

    /** The confirmation the GUI shows after {@link #changeProfilePhoto} returns (user story #219). */
    public static final String PHOTO_UPDATED = "Foto aggiornata";

    /** The text of {@link NotLoggedInException} if nobody is logged in when the photo is changed. */
    public static final String LOGIN_TO_CHANGE_PHOTO = "Accedi per cambiare la foto del profilo";

    /** A password nobody uses, hashed once, for the unknown-email case (see {@link #login}). */
    private static final String DUMMY_PASSWORD = "not-a-real-password";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String dummyHash;

    /** The logged-in user, or {@code null} when nobody is logged in. */
    private User currentUser;

    /** Constructor injection: Spring passes the repository and the encoder; the tests pass a mock. */
    public AuthService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode(DUMMY_PASSWORD);
    }

    /**
     * Logs in with email and password.
     *
     * <h2>Why the password is checked even when the email does not exist</h2>
     * <p>BCrypt is slow on purpose, about 0.1 s. If an unknown email were refused
     * at once, while a known one waited for BCrypt, anyone could find out which
     * emails are registered just by measuring the time of the answer. So exactly
     * one {@code matches} runs in both cases: against the real hash, or against
     * {@code dummyHash}.
     *
     * <h2>Why there is no {@code @Transactional}</h2>
     * <p>There is one read and no write, and the repository opens its own
     * transaction. With {@code @Transactional} here, a database that is down
     * would fail inside Spring's proxy, before this method starts, and the
     * {@code catch} below could not turn it into {@link DatabaseUnavailableException}.
     *
     * @return the logged-in user
     * @throws InvalidCredentialsException if the email or the password is wrong or empty
     * @throws DatabaseUnavailableException if the database does not answer
     */
    public User login(String email, String password) throws InvalidCredentialsException {
        if (isBlank(email) || isBlank(password)) {
            throw new InvalidCredentialsException();
        }
        // No account can have a longer password: registration refuses it, and
        // BCrypt would throw instead of answering "no".
        if (password.getBytes(StandardCharsets.UTF_8).length > UserRegistrationService.MAX_PASSWORD_BYTES) {
            throw new InvalidCredentialsException();
        }

        Optional<User> found;
        try {
            // The same normalization as registration: " Mario@Example.com" is "mario@example.com".
            found = users.findByEmail(email.trim().toLowerCase(Locale.ROOT));
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }

        // Unknown email: the password is compared with a fake hash anyway, so the
        // answer takes the same time and does not reveal which emails are registered.
        String hash = dummyHash;
        if (found.isPresent()) {
            hash = found.get().getPasswordHash();
        }
        boolean passwordMatches = passwordEncoder.matches(password, hash);
        if (found.isEmpty() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        currentUser = found.get();
        return currentUser;
    }

    /**
     * Marks a user as logged in without asking the password again: right after
     * registration, the user enters the app already logged in (user story #19,
     * criterion 9).
     */
    public void signIn(User registeredUser) {
        if (registeredUser == null) {
            throw new IllegalArgumentException("user must not be null");
        }
        this.currentUser = registeredUser;
    }

    /**
     * Changes the profile photo of the logged-in user (Taiga task #221, user
     * story #219, criteria 4-9 and 11).
     *
     * <h2>The checks</h2>
     * <p>The same as the photos of the listings, done by
     * {@link PhotoFiles#check(Path)}: JPG or PNG, at most 5 MB, a file that can
     * be opened, with the same messages ({@link ListingService#PHOTO_FORMAT_NOT_SUPPORTED},
     * {@link ListingService#PHOTO_TOO_BIG}, {@link ListingService#PHOTO_UNREADABLE}).
     * Only the copy {@value it.unicas.se.affittalo.model.ItemPhoto#THUMBNAIL_WIDTH}
     * px wide is saved: the profile never shows the photo larger than that, and
     * the original could be 5 MB.
     *
     * <h2>The logged-in user changes only after the save</h2>
     * <p>The user is read again from the database and the photo is set on that
     * copy, which is saved with {@code saveAndFlush}: the UPDATE is sent now,
     * inside the try. Only when it has succeeded does the photo go into
     * {@link #currentUser}, the same object the screens already hold. If the
     * database does not answer, {@link #currentUser} has never been touched:
     * the previous photo stays, in memory as in the database.
     *
     * <p>No {@code @Transactional}, for the same reason as {@link #login}: one
     * write only, and the repository opens its own transaction.
     *
     * @param file the path chosen by the user
     * @return the logged-in user, with the new photo
     * @throws NotLoggedInException if nobody is logged in, or the account no longer exists
     * @throws InvalidListingDataException with the exact message of criterion 5, 6 or 7
     *         (the same as the listings, hence the same exception)
     * @throws DatabaseUnavailableException if the database does not answer; the previous photo stays
     */
    public User changeProfilePhoto(Path file) throws NotLoggedInException, InvalidListingDataException {
        if (currentUser == null) {
            throw new NotLoggedInException(LOGIN_TO_CHANGE_PHOTO);
        }

        // 1. The file, before touching the database.
        CheckedPhoto photo = PhotoFiles.check(file);
        byte[] reduced = photo.thumbnail();

        // 2. The save, on a copy read again from the database.
        try {
            User stored = users.findById(currentUser.getId()).orElse(null);
            if (stored == null) {
                throw new NotLoggedInException(LOGIN_TO_CHANGE_PHOTO);
            }
            stored.setProfilePhoto(reduced);
            users.saveAndFlush(stored);
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }

        // 3. Here the photo is in the database: only now does the logged-in user change.
        currentUser.setProfilePhoto(reduced);
        return currentUser;
    }

    /** The «Esci» button. */
    public void logout() {
        currentUser = null;
    }

    /** The logged-in user, if any. */
    public Optional<User> currentUser() {
        return Optional.ofNullable(currentUser);
    }

    /** The GUI enables «Pubblica annuncio» only when this is true (user story #75, criterion 5). */
    public boolean isLoggedIn() {
        return currentUser != null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
