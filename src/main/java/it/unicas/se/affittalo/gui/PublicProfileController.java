package it.unicas.se.affittalo.gui;

import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.Review;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.service.ListingService;
import it.unicas.se.affittalo.service.ReviewService;
import it.unicas.se.affittalo.service.SearchService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/**
 * The public profile of a user (task #183): name, city, «Iscritto dal» and
 * the active listings.
 *
 * <p>Task #209 (user story #160, criteria 8 and 9) adds the section
 * «Recensioni»: first the line of {@link ReviewService#ratingLineOf}, for
 * example «4,5 ★ (12 recensioni)», then one box for every review received,
 * from the most recent (the order of {@link ReviewService#reviewsOf}). With
 * no reviews the line is «Nessuna recensione» and no box is shown. The
 * profile opens from the owner's name in the details of a listing (task
 * #184).
 *
 * <p>Task #223 (user story #219) adds the photo next to the name, or the
 * initials if the user has none. It is changed only from «Il mio profilo».
 */
public class PublicProfileController {

    static final String FXML_FILE = "profilo-pubblico.fxml";

    static final String NO_LISTINGS = "Nessun annuncio pubblicato";
    static final String MEMBER_SINCE = "Iscritto dal ";

    // Task #223: side of the round photo, the same as in the two FXML files.
    static final double PHOTO_SIZE = 96;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // Task #223: the photo and, in the same place, the initials.
    @FXML
    private ImageView photoView;

    @FXML
    private Label initialsLabel;

    @FXML
    private Label nameLabel;

    @FXML
    private Label cityLabel;

    @FXML
    private Label memberSinceLabel;

    @FXML
    private FlowPane cardPane;

    @FXML
    private Label emptyLabel;

    @FXML
    private Label formError;

    @FXML
    private Button contactButton;

    // Task #209: the section «Recensioni».
    @FXML
    private Label ratingLabel;

    @FXML
    private VBox reviewList;

    @FXML
    private Label reviewError;

    // Task #189: what «Contatta» does. Null keeps the button hidden: Navigator
    // leaves it null on the user's own profile (user story #152, criterion 2).
    private Runnable contact;

    private final User owner;
    private final ListingService listings;
    private final SearchService search;
    private final ReviewService reviews;

    private Runnable back = () -> { };
    private Consumer<Item> itemSelected = item -> { };
    private Image placeholder;

    public PublicProfileController(User owner, ListingService listings, SearchService search,
                                   ReviewService reviews) {
        this.owner = owner;
        this.listings = listings;
        this.search = search;
        this.reviews = reviews;
    }

    public void setOnBack(Runnable handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            back = () -> { };
        } else {
            back = handler;
        }
    }

    public void setOnItemSelected(Consumer<Item> handler) {
        if (handler == null) {
            // No action given: one that does nothing ("Null Object"),
            // so the callers never have to check for null.
            itemSelected = item -> { };
        } else {
            itemSelected = handler;
        }
    }

    public void setOnContact(Runnable handler) {
        contact = handler;
    }

    @FXML
    private void initialize() {
        Forms.setShown(contactButton, contact != null);
        showPhoto(owner, photoView, initialsLabel);
        nameLabel.setText(fullName(owner));
        if (owner.getCity() == null) {
            cityLabel.setText("");
        } else {
            cityLabel.setText(owner.getCity().toString());
        }
        memberSinceLabel.setText(memberSince(owner.getRegisteredAt()));
        Forms.setShown(memberSinceLabel, owner.getRegisteredAt() != null);
        placeholder = loadPlaceholder();
        reload();
        showReviews();
    }

    @FXML
    private void onContact() {
        if (contact != null) {
            contact.run();
        }
    }

    @FXML
    private void onBack() {
        back.run();
    }

    private void reload() {
        Forms.hideError(formError);
        try {
            List<Item> active = listings.activeListingsOf(owner);
            Map<Long, byte[]> covers = search.coverThumbnails(active);
            // One card for every active listing of the owner.
            List<ItemCard> cards = new ArrayList<>();
            for (Item item : active) {
                cards.add(card(item, covers.get(item.getId())));
            }
            cardPane.getChildren().setAll(cards);
            Forms.setShown(emptyLabel, active.isEmpty());
        } catch (DatabaseUnavailableException unreachable) {
            cardPane.getChildren().clear();
            Forms.setShown(emptyLabel, false);
            Forms.showError(formError, unreachable.getMessage());
        }
    }

    /**
     * Task #209: the average and the list of the reviews received (criteria
     * 8 and 9). It has its own red label: if the database cannot be reached
     * the message appears here, and the listings above keep their own.
     */
    private void showReviews() {
        Forms.hideError(reviewError);
        try {
            ratingLabel.setText(reviews.ratingLineOf(owner));
            List<VBox> boxes = new ArrayList<>();
            for (Review review : reviews.reviewsOf(owner)) {
                boxes.add(reviewBox(review));
            }
            reviewList.getChildren().setAll(boxes);
            Forms.setShown(reviewList, !boxes.isEmpty());
        } catch (DatabaseUnavailableException unreachable) {
            ratingLabel.setText("");
            reviewList.getChildren().clear();
            Forms.setShown(reviewList, false);
            Forms.showError(reviewError, unreachable.getMessage());
        }
    }

    /** One review: «★★★★☆ · Laura Bianchi · 12/12/2026», then the comment if there is one. */
    //Usato anche da «Il mio profilo» (ProfileController.showMyReviews)
    static VBox reviewBox(Review review) {
        Label heading = new Label(describeReview(review));
        heading.getStyleClass().add("etichetta");
        VBox box = new VBox(4, heading);
        box.getStyleClass().add("recensione");
        if (review.getComment() != null) {
            Label comment = new Label(review.getComment());
            comment.setWrapText(true);
            box.getChildren().add(comment);
        }
        return box;
    }

    /** The first line of a review: the stars, the author and the day it was written. */
    static String describeReview(Review review) {
        return stars(review.getRating()) + " · " + fullName(review.getAuthor()) + " · "
                + Forms.DATE_SHOWN.format(review.getCreatedAt());
    }

    /** The rating as five stars, full ones first: 4 → «★★★★☆». */
    static String stars(int rating) {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= Review.MAX_RATING; i++) {
            if (i <= rating) {
                text.append(ReviewController.FULL_STAR);
            } else {
                text.append(ReviewController.EMPTY_STAR);
            }
        }
        return text.toString();
    }

    private ItemCard card(Item item, byte[] cover) {
        ItemCard card = new ItemCard(item, ItemCard.toImage(cover, placeholder));
        card.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2) {
                itemSelected.accept(item);
            }
        });
        return card;
    }

    //Usato anche da «I miei annunci» di ProfileController
    static Image loadPlaceholder() {
        URL url = PublicProfileController.class.getResource(ItemListController.PLACEHOLDER_IMAGE);
        if (url == null) {
            return null;
        }
        return new Image(url.toExternalForm());
    }

    /**
     * Task #223: shows the profile photo of the user or, if there is none (or
     * its bytes are not a readable image), the initials in its place. The
     * photo fills the circle: what does not fit in a square is cut.
     */
    //Usato anche da «Il mio profilo» (ProfileController)
    static void showPhoto(User user, ImageView photoView, Label initialsLabel) {
        Image photo = ItemCard.toImage(user.getProfilePhoto(), null);
        photoView.setImage(photo);
        if (photo != null) {
            photoView.setViewport(ItemCard.topViewport(photo.getWidth(), photo.getHeight(), PHOTO_SIZE, PHOTO_SIZE));
        }
        initialsLabel.setText(initials(user));
        Forms.setShown(photoView, photo != null);
        Forms.setShown(initialsLabel, photo == null);
    }

    /** The first letters of name and surname: Mario Rossi → «MR». */
    static String initials(User user) {
        return firstLetter(user.getFirstName()) + firstLetter(user.getLastName());
    }

    private static String firstLetter(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return name.trim().substring(0, 1).toUpperCase(Locale.ROOT);
    }

    static String fullName(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }

    static String memberSince(LocalDateTime registeredAt) {
        if (registeredAt == null) {
            return "";
        }
        return MEMBER_SINCE + DATE.format(registeredAt);
    }
}
