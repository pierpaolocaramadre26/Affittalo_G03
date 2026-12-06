package it.unicas.se.affittalo.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;

public record SearchFilters(String keyword, LocalDate from, LocalDate to, BigDecimal maxPrice,
                            Category category, City city) {

    public static SearchFilters none() {
        return new SearchFilters(null, null, null, null, null, null);
    }

    public boolean hasDates() {
        return from != null && to != null;
    }
}
