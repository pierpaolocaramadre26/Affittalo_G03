package it.unicas.se.affittalo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A kind of item, e.g. "Fai da te" or "Campeggio" (user stories #3 and #8). */
@Entity
@Table(name = "categories",
       uniqueConstraints = @UniqueConstraint(name = "uk_categories_name", columnNames = "name"))
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", length = 50, nullable = false)
    private String name;

    /** Required by JPA. */
    protected Category() {
    }

    /** @throws IllegalArgumentException if the name is null or blank */
    public Category(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be null or blank");
        }
        this.name = name.trim();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    /** Same id, same category: see {@link City#equals(Object)} for why the GUI needs it. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Category category && id != null && id.equals(category.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return Category.class.hashCode();
    }

    /** What a ComboBox shows. */
    @Override
    public String toString() {
        return name;
    }
}
