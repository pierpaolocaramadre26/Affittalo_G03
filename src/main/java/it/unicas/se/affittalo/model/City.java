package it.unicas.se.affittalo.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * An Italian municipality with its coordinates (user stories #19, #80, #90).
 *
 * <p>Users and items point to a city instead of storing a free-text name. Two
 * reasons. The registration form must offer a list of municipalities to choose
 * from (#19, criterion 2), and a list needs a table. And in Sprint II the
 * search sorts items by distance, which needs latitude and longitude: they are
 * stored here once, and nowhere else (third normal form).
 *
 * <p>The pair (name, province) is unique, not the name alone: Italy has more
 * than one municipality with the same name in different provinces.
 */
@Entity
@Table(name = "cities",
       uniqueConstraints = @UniqueConstraint(name = "uk_cities_name_province",
                                             columnNames = {"name", "province"}))
public class City {

    /** Database-generated key (AUTO_INCREMENT on MySQL). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", length = 80, nullable = false)
    private String name;

    /** Two-letter province code, e.g. "FR". */
    @Column(name = "province", length = 2, nullable = false)
    private String province;

    /**
     * DECIMAL(9,6): three digits before the point and six after, about ten
     * centimetres of precision. BigDecimal and not double, so that the value
     * written is exactly the value read back.
     */
    @Column(name = "latitude", precision = 9, scale = 6, nullable = false)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6, nullable = false)
    private BigDecimal longitude;

    /** Required by JPA: Hibernate creates the object empty, then fills the fields. */
    protected City() {
    }

    /**
     * Creates a city that is not saved yet (its id is assigned on save).
     *
     * @throws IllegalArgumentException if the name is blank, the province is not
     *         two characters, or a coordinate is missing or out of range
     */
    public City(String name, String province, BigDecimal latitude, BigDecimal longitude) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be null or blank");
        }
        if (province == null || province.trim().length() != 2) {
            throw new IllegalArgumentException("province must be a two-letter code");
        }
        if (latitude == null || latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("latitude must be between -90 and 90");
        }
        if (longitude == null || longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("longitude must be between -180 and 180");
        }
        this.name = name.trim();
        this.province = province.trim().toUpperCase();
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getProvince() {
        return province;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    /**
     * Two cities are the same city when they have the same id.
     *
     * <p>The GUI needs this: the city of the logged-in user and the cities in
     * a ComboBox are loaded at different times, so they are different Java
     * objects, and {@code comboBox.setValue(user.getCity())} must still select
     * the right row. A city not saved yet (id {@code null}) equals only itself.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof City city && id != null && id.equals(city.id);
    }

    /**
     * The same value for every city, which is always consistent with
     * {@link #equals(Object)}. It cannot depend on the id: the id changes from
     * {@code null} to a number when the city is saved, and an object whose hash
     * code changes gets lost inside a {@code HashSet}.
     */
    @Override
    public int hashCode() {
        return City.class.hashCode();
    }

    /** What a ComboBox shows: "Cassino (FR)". */
    @Override
    public String toString() {
        return name + " (" + province + ")";
    }
}
