package it.unicas.se.affittalo.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.config.PasswordConfig;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.error.InvalidListingDataException;
import it.unicas.se.affittalo.error.NotLoggedInException;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.CityRepository;
import it.unicas.se.affittalo.repository.UserRepository;

/**
 * The change of the profile photo (Taiga task #222, user story #219): the
 * Definition of Done asks for one test per case of the task, here in the same
 * order.
 *
 * <p>The photos are the files of {@code src/test/resources/photos}, already
 * used by {@link PhotoRulesTest}:
 * <ul>
 *   <li>{@code trapano.jpg}: a valid JPG, 240 x 160;</li>
 *   <li>{@code bicicletta.png}: a valid PNG, 300 x 200;</li>
 *   <li>{@code lampada.gif}: a real GIF image, a format we do not accept.</li>
 * </ul>
 * The PDF, the file of 6 MB and the damaged JPG are built in memory and
 * written in a {@link TempDir}, which JUnit deletes at the end.
 *
 * <p>The tests run on H2, through the real {@link AuthService} and the real
 * repository. As in {@link PhotoRulesTest} the transaction of the test is
 * switched off ({@code NOT_SUPPORTED}): what {@code saveAndFlush} writes is
 * really in the database, and each test reads the user back from there.
 * {@link #cleanUp()} deletes everything by hand.
 *
 * <p>The messages are written here as literal strings, not taken from the
 * constants of {@link ListingService}: the test checks the exact words of the
 * acceptance criteria, so a change to the text would make it fail.
 */
@DataJpaTest
@Import({ AuthService.class, PasswordConfig.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("#222 Foto di profilo (storia #219)")
class ProfilePhotoTest {

    @Autowired
    private AuthService auth;

    @Autowired
    private UserRepository users;

    @Autowired
    private CityRepository cities;

    @Autowired
    private PasswordEncoder encoder;

    @TempDir
    Path folder;

    /** The logged-in user, saved in the database without a photo. */
    private User mario;

    @BeforeEach
    void setUp() {
        City cassino = cities.save(new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000")));
        mario = users.save(new User("Mario", "Rossi", "mario@example.com",
                "$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy", cassino));
        auth.signIn(mario);
    }

    @AfterEach
    void cleanUp() {
        auth.logout();
        // Children before parents, because of the foreign key.
        users.deleteAll();
        cities.deleteAll();
    }

    /* ------------------------------------------------------- foto valide */

    @Test
    @DisplayName("JPG valido: salvata solo la copia larga 480 px (240 x 160 diventa 480 x 320)")
    void validJpgSavesThe480PixelCopy() throws Exception {
        User returned = auth.changeProfilePhoto(resource("trapano.jpg"));

        byte[] saved = photoInDatabase();
        assertNotNull(saved, "the photo must be in the database");
        BufferedImage image = TestPhotos.decode(saved);
        assertEquals(480, image.getWidth());
        assertEquals(320, image.getHeight());
        // Only the reduced copy: not the bytes of the original file.
        assertFalse(Arrays.equals(Files.readAllBytes(resource("trapano.jpg")), saved),
                "the original must not be saved, only the copy");
        // The logged-in user, the same object the screens hold, has the same photo.
        assertSame(mario, returned);
        assertArrayEquals(saved, auth.currentUser().orElseThrow().getProfilePhoto());
    }

    @Test
    @DisplayName("PNG valido: ammesso, salvata la copia larga 480 px (300 x 200 diventa 480 x 320)")
    void validPngIsAccepted() throws Exception {
        auth.changeProfilePhoto(resource("bicicletta.png"));

        BufferedImage image = TestPhotos.decode(photoInDatabase());
        assertEquals(480, image.getWidth());
        assertEquals(320, image.getHeight());
    }

    /* ------------------------------------------------------ foto rifiutate */

    @Test
    @DisplayName("GIF: «Formato non supportato, usa JPG o PNG», nessuna foto salvata")
    void gifRefused() {
        assertRefused(resource("lampada.gif"), "Formato non supportato, usa JPG o PNG");
    }

    @Test
    @DisplayName("PDF: «Formato non supportato, usa JPG o PNG», nessuna foto salvata")
    void pdfRefused() {
        Path pdf = TestPhotos.file(folder, "documento.pdf",
                "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII));

        assertRefused(pdf, "Formato non supportato, usa JPG o PNG");
    }

    @Test
    @DisplayName("file di 6 MB: «La foto supera i 5 MB», nessuna foto salvata")
    void sixMegabytesRefused() throws IOException {
        // A real JPG followed by zeros up to 6 MB: the image would still open,
        // so only the size can be the reason of the refusal.
        byte[] jpg = Files.readAllBytes(resource("trapano.jpg"));
        Path big = TestPhotos.file(folder, "grande.jpg", Arrays.copyOf(jpg, 6 * 1024 * 1024));

        assertRefused(big, "La foto supera i 5 MB");
    }

    @Test
    @DisplayName("file .jpg rovinato: «Impossibile leggere la foto», nessuna foto salvata")
    void damagedJpgRefused() throws IOException {
        // It starts like every JPG (the signature FF D8 FF), so the format is
        // right, but what follows is no longer an image.
        byte[] jpg = Files.readAllBytes(resource("trapano.jpg"));
        byte[] damaged = Arrays.copyOf(jpg, jpg.length);
        Arrays.fill(damaged, 3, damaged.length, (byte) 0x55);
        Path file = TestPhotos.file(folder, "rovinata.jpg", damaged);

        assertRefused(file, "Impossibile leggere la foto");
    }

    /* ------------------------------------------------ sostituzione ed errori */

    @Test
    @DisplayName("seconda foto: sostituisce la prima, nel database e nell'utente collegato")
    void secondPhotoReplacesTheFirst() throws Exception {
        auth.changeProfilePhoto(resource("trapano.jpg"));
        byte[] first = photoInDatabase();

        auth.changeProfilePhoto(resource("bicicletta.png"));

        byte[] second = photoInDatabase();
        assertFalse(Arrays.equals(first, second), "the second photo must replace the first");
        // The second file is a PNG: the copy saved is a PNG too.
        assertEquals((byte) 0x89, second[0]);
        assertEquals('P', second[1]);
        assertArrayEquals(second, auth.currentUser().orElseThrow().getProfilePhoto());
    }

    /**
     * The save fails after the photo has passed every check. The service is
     * built by hand around a mock repository: {@code findById} reads the real
     * user from H2, {@code saveAndFlush} fails as a database that stopped
     * answering. The first photo was saved for real just before, so both the
     * database and the logged-in user must still have it.
     */
    @Test
    @DisplayName("errore nel salvataggio: «Servizio non disponibile», resta la foto precedente")
    void failedSaveKeepsThePreviousPhoto() throws Exception {
        auth.changeProfilePhoto(resource("trapano.jpg"));
        byte[] previous = photoInDatabase();
        User loggedIn = auth.currentUser().orElseThrow();

        UserRepository failing = mock(UserRepository.class);
        when(failing.findById(mario.getId())).thenAnswer(call -> users.findById(mario.getId()));
        when(failing.saveAndFlush(any(User.class)))
                .thenThrow(new DataAccessResourceFailureException("Communications link failure"));
        AuthService failingAuth = new AuthService(failing, encoder);
        failingAuth.signIn(loggedIn);

        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class,
                () -> failingAuth.changeProfilePhoto(resource("bicicletta.png")));

        assertEquals("Servizio non disponibile, riprova più tardi", e.getMessage());
        assertArrayEquals(previous, photoInDatabase(), "the database must keep the previous photo");
        assertArrayEquals(previous, loggedIn.getProfilePhoto(), "the logged-in user must keep the previous photo");
    }

    @Test
    @DisplayName("nessun utente collegato: rifiutato, nessuna foto salvata")
    void nobodyLoggedInIsRefused() {
        auth.logout();

        NotLoggedInException e = assertThrows(NotLoggedInException.class,
                () -> auth.changeProfilePhoto(resource("trapano.jpg")));

        assertEquals("Accedi per cambiare la foto del profilo", e.getMessage());
        assertNull(photoInDatabase());
    }

    /* ------------------------------------------------------------ helpers */

    /** The profile photo of Mario, read back from the database. */
    private byte[] photoInDatabase() {
        return users.findById(mario.getId()).orElseThrow().getProfilePhoto();
    }

    /** Refused with the given message, and no photo in the database nor in the logged-in user. */
    private void assertRefused(Path file, String message) {
        InvalidListingDataException refused = assertThrows(InvalidListingDataException.class,
                () -> auth.changeProfilePhoto(file));
        assertEquals(message, refused.getMessage());
        assertNull(photoInDatabase(), "no photo must be saved");
        assertNull(auth.currentUser().orElseThrow().getProfilePhoto(), "the logged-in user must have no photo");
    }

    /**
     * A file of {@code src/test/resources/photos} as a {@link Path}, as in
     * {@link PhotoRulesTest}: the service reads it as it reads the file chosen
     * in the file chooser.
     */
    private static Path resource(String name) {
        URL url = ProfilePhotoTest.class.getResource("/photos/" + name);
        if (url == null) {
            throw new IllegalStateException("missing test file: src/test/resources/photos/" + name);
        }
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
