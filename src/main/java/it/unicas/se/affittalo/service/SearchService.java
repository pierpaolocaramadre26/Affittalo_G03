package it.unicas.se.affittalo.service;

import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.repository.ItemRepository;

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
 * }</pre>
 *
 * <p>The ComboBoxes are filled by {@link CatalogService#categories()} and
 * {@link CatalogService#cities()}, so their values are already the
 * {@link Category} and {@link City} objects this method expects.
 */
@Service
public class SearchService {

    private final ItemRepository items;

    public SearchService(ItemRepository items) {
        this.items = items;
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
}
