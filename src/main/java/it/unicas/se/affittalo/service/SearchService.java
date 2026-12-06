package it.unicas.se.affittalo.service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.repository.ItemPhotoRepository;
import it.unicas.se.affittalo.repository.ItemRepository;
import it.unicas.se.affittalo.repository.ItemThumbnail;

/**
 * The list of listings with its two filters, «Categoria» and «Città»
 * (task #72, user story #8). The list screen (task #71) calls only this
 * class: the GUI must not use the repositories (user story #84, criterion 7).
 *
 * <h2>How the screen of task #71 uses it</h2>
 * <pre>{@code
 * // On opening, and after «Azzera filtri» (criteria 1 and 6): no filter.
 * List<Item> all = searchService.filter(null, null);
 *
 * // Whenever a ComboBox changes (criteria 3, 4 and 5): pass the two selected
 * // values; a ComboBox with nothing selected gives null, i.e. "any".
 * List<Item> shown = searchService.filter(categoryBox.getValue(), cityBox.getValue());
 *
 * // An empty list means «Nessun annuncio trovato» (criterion 7).
 *
 * // Then the covers of the cards, with one call for the whole list
 * // (task #142, user story #141): id of the listing -> cover thumbnail.
 * Map<Long, byte[]> covers = searchService.coverThumbnails(shown);
 * byte[] cover = covers.get(item.getId());   // null = no photo: placeholder
 * }</pre>
 *
 * <p>The ComboBoxes are filled by {@link CatalogService#categories()} and
 * {@link CatalogService#cities()}, so their values are already the
 * {@link Category} and {@link City} objects this method expects.
 */
@Service
public class SearchService {

    private final ItemRepository items;
    private final ItemPhotoRepository photos;

    public SearchService(ItemRepository items, ItemPhotoRepository photos) {
        this.items = items;
        this.photos = photos;
    }

    /**
     * The active listings of a category and of a city; each filter is optional.
     *
     * <table>
     *   <caption>What each combination returns</caption>
     *   <tr><th>category</th><th>city</th><th>result</th></tr>
     *   <tr><td>null</td><td>null</td><td>every active listing</td></tr>
     *   <tr><td>set</td><td>null</td><td>the active listings of that category</td></tr>
     *   <tr><td>null</td><td>set</td><td>the active listings of that city</td></tr>
     *   <tr><td>set</td><td>set</td><td>the active listings of that category <b>and</b> that city</td></tr>
     * </table>
     *
     * <p>Suspended listings are never returned. The filtering is done by the
     * database ({@link ItemRepository#findActiveByCategoryAndCity}), not here.
     *
     * @param category the category to keep, or {@code null} for any category
     * @param city     the city to keep, or {@code null} for any city
     * @return the matching listings, newest first, with owner, category and city
     *         already loaded; an empty list (never {@code null}) if none match
     * @throws DatabaseUnavailableException if the database cannot be reached
     *         («Servizio non disponibile, riprova più tardi»)
     */
    public List<Item> filter(Category category, City city) {
        // The repository works with ids; null stays null and means "no filter".
        Long categoryId = category == null ? null : category.getId();
        Long cityId = city == null ? null : city.getId();
        try {
            return items.findActiveByCategoryAndCity(categoryId, cityId);
        } catch (DataAccessException | TransactionException unreachable) {
            // Same translation as CatalogService: the GUI never sees Spring exceptions.
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    /**
     * The cover thumbnails of the listings shown in the list, one per card
     * (Taiga task #142, user story #141, criteria 2, 7 and 8).
     *
     * <h2>Why one call for the whole list</h2>
     * <p>The list can show 200 cards. Asking for the cover of each card
     * separately would mean 200 queries (the "N+1 selects" problem described
     * in {@link ItemRepository}) and the list would appear too slowly
     * (criterion 8: less than 2 seconds). Here every id goes into a single
     * {@code ... where item_id in (...)} query,
     * {@link ItemPhotoRepository#findCoverThumbnailsByItemIds}, that reads only
     * the 120 px thumbnails: the original photos (up to 5 MB each) never leave
     * the database.
     *
     * <h2>How to read the result</h2>
     * <ul>
     *   <li>the key is the id of the listing, the value the bytes of its
     *       cover thumbnail (JPG or PNG);</li>
     *   <li>a listing without photos (only data saved before photos became
     *       required) is <b>not</b> in the map: {@code get} returns
     *       {@code null} and the card shows the placeholder (criterion 7).</li>
     * </ul>
     *
     * @param shown the listings returned by {@link #filter}, in any order
     * @return id of the listing → cover thumbnail; empty (never {@code null})
     *         if no listing has a photo. {@code get(null)} is allowed and
     *         returns {@code null}
     * @throws DatabaseUnavailableException if the database cannot be reached
     *         («Servizio non disponibile, riprova più tardi»)
     */
    public Map<Long, byte[]> coverThumbnails(List<Item> shown) {
        Map<Long, byte[]> covers = new HashMap<>();

        // The ids of the listings, once each. A listing not yet saved has no id
        // and therefore no photo in the database: it is simply left out.
        List<Long> ids = shown == null ? List.of() : shown.stream()
                .map(Item::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // No listing, no question to the database ("Nessun annuncio trovato").
        if (ids.isEmpty()) {
            return Collections.unmodifiableMap(covers);
        }

        try {
            for (ItemThumbnail cover : photos.findCoverThumbnailsByItemIds(ids)) {
                covers.put(cover.itemId(), cover.thumbnail());
            }
        } catch (DataAccessException | TransactionException unreachable) {
            // Same translation as filter(): the GUI shows the message and «Riprova».
            throw new DatabaseUnavailableException(unreachable);
        }

        // Read-only for the caller: the screen only looks covers up, it never changes them.
        return Collections.unmodifiableMap(covers);
    }
}
