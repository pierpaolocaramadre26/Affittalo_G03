package it.unicas.se.affittalo.service;

import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Category;
import it.unicas.se.affittalo.model.City;
import it.unicas.se.affittalo.repository.CategoryRepository;
import it.unicas.se.affittalo.repository.CityRepository;

@Service
public class CatalogService {

    private final CityRepository cities;
    private final CategoryRepository categories;

    public CatalogService(CityRepository cities, CategoryRepository categories) {
        this.cities = cities;
        this.categories = categories;
    }

    public List<City> cities() {
        try {
            return cities.findAllByOrderByNameAsc();
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public List<Category> categories() {
        try {
            return categories.findAllByOrderByNameAsc();
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }
}
