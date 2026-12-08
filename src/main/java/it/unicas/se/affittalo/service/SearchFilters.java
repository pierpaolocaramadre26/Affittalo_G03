package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;

/**
 * The filters of the list screen («Cerca», «Dal», «Al», «Prezzo minimo»,
 * «Prezzo massimo», «Categoria», «Città»). Every value is optional:
 * {@code null} means "no filter".
 *
 * @param minPrice the lowest price per day to keep, or {@code null} for no lower limit
 * @param maxPrice the highest price per day to keep, or {@code null} for no upper limit
 */
public record SearchFilters(String keyword, LocalDate from, LocalDate to, BigDecimal minPrice,
                            BigDecimal maxPrice, Category category, City city) {

    /**
     * The filters without a minimum price, as they were before «Prezzo minimo»
     * was added. Kept so that the code and the tests written for the six
     * original filters keep working unchanged.
     */
    public SearchFilters(String keyword, LocalDate from, LocalDate to, BigDecimal maxPrice,
                         Category category, City city) {
        this(keyword, from, to, null, maxPrice, category, city);
    }

    public static SearchFilters none() {
        return new SearchFilters(null, null, null, null, null, null, null);
    }

    public boolean hasDates() {
        return from != null && to != null;
    }
}
