package it.unicas.se.affittalo.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.UserRepository;
import it.unicas.se.affittalo.service.AuthService;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;

/**
 * The profile photo on the two profile screens (task #223, user story #219).
 *
 * <p>The {@link AuthService} is the real one, around a mock repository: so
 * the tests check the screen together with the rule "first the save, then the
 * photo". The window that chooses the file cannot be used without a screen:
 * {@link ProfileController#changePhoto} is called with the file, as
 * PublishPhotosScreenTest does for the photos of a listing.
 */
@DisplayName("Profile photo in «Il mio profilo» and in the public profile (task #223)")
class ProfilePhotoScreenTest {

    private static final long TIMEOUT_SECONDS = 10;

    private static final City CASSINO =
            new City("Cassino", "FR", new BigDecimal("41.492000"), new BigDecimal("13.831000"));

    private UserRepository users;
    private AuthService auth;
    private User mario;
    private ProfileController controller;

    @BeforeAll
    static void startJavaFxWithoutWindows() throws Exception {
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("java.awt.headless", "true");
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> started.countDown());
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "JavaFX did not start");
        Platform.setImplicitExit(false);
    }

    @BeforeEach
    void logIn() {
        mario = mario();
        users = mock(UserRepository.class);
        // The copy read again from the database is another object, as with Hibernate.
        when(users.findById(1L)).thenAnswer(call -> Optional.of(mario()));
        auth = new AuthService(users, mock(PasswordEncoder.class));
        auth.signIn(mario);
    }

    @Test
    @DisplayName("criterion 1: my photo is at the top, round, next to the name")
    void photoNextToTheName() throws Exception {
        mario.setProfilePhoto(Files.readAllBytes(resource("trapano.jpg")));
        Parent view = openProfile();

        assertPhotoShown(view);
        ImageView photo = photo(view);
        assertEquals(96, photo.getFitWidth());
        assertEquals(96, photo.getFitHeight());
        assertEquals(48, ((Circle) photo.getClip()).getRadius());
        // 240 x 160: the square in the middle, so the circle is full and the photo not stretched.
        assertEquals(160, photo.getViewport().getWidth());
        assertEquals(160, photo.getViewport().getHeight());
        assertEquals(40, photo.getViewport().getMinX());
        // The same row holds the photo and the name.
        assertSame(photo.getParent().getParent(), label(view, "nameLabel").getParent().getParent());
    }

    @Test
    @DisplayName("criteria 2 and 3: a newly registered user has no photo and sees the initials")
    void initialsWithoutPhoto() throws Exception {
        assertNull(mario.getProfilePhoto());
        Parent view = openProfile();

        assertInitialsShown(view, "MR");
        assertTrue(label(view, "initialsLabel").getStyleClass().contains("avatar"));
    }

    @Test
    @DisplayName("initials: first letter of name and surname, upper case; unreadable bytes → initials")
    void initials() throws Exception {
        assertEquals("ÈD", PublicProfileController.initials(
                new User("èlia", " de Luca", "elia@example.com", "x".repeat(60), CASSINO)));

        mario.setProfilePhoto("not an image".getBytes(StandardCharsets.UTF_8));
        assertInitialsShown(openProfile(), "MR");
    }

    @Test
    @DisplayName("criterion 4: «Cambia foto», secondary button, chooses a JPG or PNG file")
    void changePhotoButton() throws Exception {
        Button button = (Button) openProfile().lookup("#photoButton");

        assertEquals("Cambia foto", button.getText());
        assertTrue(button.getStyleClass().contains("secondario"));
        assertNotNull(button.getOnAction());
        FileChooser chooser = onFx(() -> ProfileController.photoChooser());
        assertEquals("Cambia foto", chooser.getTitle());
        assertEquals(1, chooser.getExtensionFilters().size());
        assertEquals(List.of("*.jpg", "*.jpeg", "*.png"), chooser.getExtensionFilters().get(0).getExtensions());
    }

    @Test
    @DisplayName("criterion 9: the photo and «Foto aggiornata» appear only after the save")
    void updatedOnlyAfterTheSave() throws Exception {
        Parent view = openProfile();
        Label done = label(view, "photoDoneLabel");
        assertFalse(done.isVisible());
        // During the save the screen has not changed yet.
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> {
            assertFalse(done.isVisible(), "«Foto aggiornata» before the save");
            assertInitialsShown(view, "MR");
            return call.getArgument(0);
        });

        changePhoto("trapano.jpg");

        assertPhotoShown(view);
        assertTrue(done.isVisible());
        assertEquals("Foto aggiornata", done.getText());
        assertFalse(label(view, "formError").isVisible());

        // A second photo takes the place of the first at once.
        Image first = photo(view).getImage();
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));
        changePhoto("bicicletta.png");
        assertPhotoShown(view);
        assertNotSame(first, photo(view).getImage());
    }

    @Test
    @DisplayName("criterion 9: the save fails → red message, no «Foto aggiornata», the previous photo stays")
    void failedSaveKeepsThePreviousPhoto() throws Exception {
        Parent view = openProfile();
        changePhoto("trapano.jpg");
        Image previous = photo(view).getImage();
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataAccessResourceFailureException("down"));

        changePhoto("bicicletta.png");

        assertRedMessage(view, "Servizio non disponibile, riprova più tardi");
        assertPhotoShown(view);
        assertSame(previous, photo(view).getImage());
    }

    @Test
    @DisplayName("a refused file: the message of the service in the red label; a valid one clears it")
    void refusedFile() throws Exception {
        Parent view = openProfile();

        changePhoto("lampada.gif");
        assertRedMessage(view, "Formato non supportato, usa JPG o PNG");
        assertInitialsShown(view, "MR");

        changePhoto("trapano.jpg");
        assertFalse(label(view, "formError").isVisible());
        assertPhotoShown(view);
    }

    @Test
    @DisplayName("criterion 10: the public profile shows the same photo, or the initials, without «Cambia foto»")
    void publicProfile() throws Exception {
        Parent withoutPhoto = openPublicProfile();
        assertInitialsShown(withoutPhoto, "MR");
        assertNull(withoutPhoto.lookup("#photoButton"));

        mario.setProfilePhoto(Files.readAllBytes(resource("trapano.jpg")));
        Parent withPhoto = openPublicProfile();
        assertPhotoShown(withPhoto);
        assertEquals(48, ((Circle) photo(withPhoto).getClip()).getRadius());
        assertNull(withPhoto.lookup("#photoButton"));
    }

    // =================================================================== helpers

    private Parent openProfile() throws Exception {
        ListingService listings = mock(ListingService.class);
        when(listings.myListings()).thenReturn(List.of());
        controller = new ProfileController(auth, listings);
        return onFx(() -> Navigator.load(ProfileController.FXML_FILE, controller));
    }

    /** The content of the ScrollPane: lookup does not enter it before the first layout. */
    private Parent openPublicProfile() throws Exception {
        SearchService search = mock(SearchService.class);
        when(search.coverThumbnails(any())).thenReturn(Map.of());
        PublicProfileController publicProfile = new PublicProfileController(mario, mock(ListingService.class),
                search, mock(ReviewService.class));
        ScrollPane view = (ScrollPane) onFx(() -> Navigator.load(PublicProfileController.FXML_FILE, publicProfile));
        return (Parent) view.getContent();
    }

    private void changePhoto(String file) throws Exception {
        Path path = resource(file);
        onFx(() -> {
            controller.changePhoto(path);
            return null;
        });
    }

    private static void assertPhotoShown(Parent view) {
        assertTrue(photo(view).isVisible());
        assertNotNull(photo(view).getImage());
        assertFalse(label(view, "initialsLabel").isVisible());
    }

    private static void assertInitialsShown(Parent view, String initials) {
        assertFalse(photo(view).isVisible());
        assertTrue(label(view, "initialsLabel").isVisible());
        assertEquals(initials, label(view, "initialsLabel").getText());
    }

    private static void assertRedMessage(Parent view, String message) {
        Label error = label(view, "formError");
        assertTrue(error.isVisible());
        assertTrue(error.getStyleClass().contains("messaggio-errore"));
        assertEquals(message, error.getText());
        assertFalse(label(view, "photoDoneLabel").isVisible());
    }

    private static User mario() {
        User mario = new User("Mario", "Rossi", "mario.rossi@example.com", "x".repeat(60), CASSINO);
        ReflectionTestUtils.setField(mario, "id", 1L);
        return mario;
    }

    private static ImageView photo(Parent view) {
        return (ImageView) view.lookup("#photoView");
    }

    private static Label label(Parent view, String fxId) {
        Label label = (Label) view.lookup("#" + fxId);
        assertNotNull(label, "No label " + fxId);
        return label;
    }

    private static Path resource(String name) throws Exception {
        URL url = ProfilePhotoScreenTest.class.getResource("/photos/" + name);
        assertNotNull(url, "missing test file " + name);
        return Path.of(url.toURI());
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
