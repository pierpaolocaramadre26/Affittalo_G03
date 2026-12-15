package it.unicas.se.affittalo.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import it.unicas.se.affittalo.model.City;

/** CityRepository on an in-memory H2 database (each test rolled back). */
@DataJpaTest
@DisplayName("CityRepository on H2")
class CityRepositoryTest {

    @Autowired
    private CityRepository cities;

    private static City city(String name, String province) {
        return new City(name, province, new BigDecimal("41.000000"), new BigDecimal("13.000000"));
    }

    @Test
    @DisplayName("lists the cities in alphabetical order, for the ComboBoxes")
    void alphabeticalOrder() {
        cities.save(city("Sora", "FR"));
        cities.save(city("Cassino", "FR"));
        cities.save(city("Frosinone", "FR"));

        List<String> names = new ArrayList<>();
        for (City city : cities.findAllByOrderByNameAsc()) {
            names.add(city.getName());
        }

        assertEquals(List.of("Cassino", "Frosinone", "Sora"), names);
    }

    @Test
    @DisplayName("finds a municipality by name and province")
    void findByNameAndProvince() {
        cities.save(city("Cassino", "FR"));

        assertTrue(cities.findByNameAndProvince("Cassino", "FR").isPresent());
        assertTrue(cities.findByNameAndProvince("Cassino", "RM").isEmpty());
    }

    @Test
    @DisplayName("the same name is allowed in another province, but not twice in the same one")
    void uniqueNameAndProvince() {
        cities.saveAndFlush(city("Castro", "LE"));
        cities.saveAndFlush(city("Castro", "BG"));

        assertThrows(DataIntegrityViolationException.class, () -> cities.saveAndFlush(city("Castro", "LE")));
    }

    @Test
    @DisplayName("a saved city equals the same city read again, so ComboBoxes can select it")
    void savedCityEqualsItselfReadAgain() {
        City saved = cities.saveAndFlush(city("Cassino", "FR"));

        assertEquals(saved, cities.findById(saved.getId()).orElseThrow());
    }
}
