package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;

/**
 * The data of the publish form (user story #3, criterion 2), exactly as the
 * GUI receives it: not yet validated. {@link ListingService#publish} checks it.
 *
 * <p>A record, like {@link RegistrationRequest}: an immutable data carrier.
 *
 * <p>Category and city are the objects picked in the two ComboBoxes, not typed
 * names. Price and deposit are {@link BigDecimal}, never {@code double}: money
 * needs exact cents ({@code 0.1 + 0.2} is not {@code 0.3} with a double).
 * Turning the text of the field ("12,50") into a number is the job of the GUI
 * (task #70); if the text is not a number the GUI cannot build the request.
 *
 * @param title       required
 * @param description optional, may be null or blank
 * @param category    required, must exist in the database
 * @param city        required
 * @param pricePerDay required, euro per day, greater than 0
 * @param deposit     required, euro, 0 or more
 * @param photos      required, 1 to 5 files chosen by the owner (Taiga task
 *                    #136, user story #128); the index in the list is the
 *                    position of the photo, so the first one is the cover.
 *                    The service reads and checks each file: here they are
 *                    only paths, exactly as the file chooser returns them
 */
public record PublishRequest(
        String title,
        String description,
        Category category,
        City city,
        BigDecimal pricePerDay,
        BigDecimal deposit,
        List<Path> photos) {
}
