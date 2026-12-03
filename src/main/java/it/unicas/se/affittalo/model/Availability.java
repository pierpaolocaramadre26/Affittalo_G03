package it.unicas.se.affittalo.model;

import java.time.LocalDate;

import org.hibernate.annotations.Check;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A period in which the owner makes an item available for rent (user story
 * #96). Both dates are included: from 5 to 5 is one day.
 *
 * <p>The rule "the end is not before the start" is checked twice, like the
 * price of {@link Item}: in the constructor and by the CHECK constraint below.
 *
 * <p>The index on (item_id, start_date, end_date) serves the question the
 * booking screens will ask most often: "which periods of this item touch
 * these dates?". The item comes first because every such query filters on it.
 */
@Entity
@Table(name = "availabilities",
        indexes = @Index(name = "idx_availabilities_item_dates", columnList = "item_id, start_date, end_date"))
@Check(name = "ck_availabilities_dates", constraints = "end_date >= start_date")
public class Availability {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "item_id", nullable = false, foreignKey = @ForeignKey(name = "fk_availabilities_item"))
    private Item item;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** Required by JPA. */
    protected Availability() {
    }

    /**
     * @throws IllegalArgumentException if a value is null or the end comes before the start
     */
    public Availability(Item item, LocalDate startDate, LocalDate endDate) {
        if (item == null) {
            throw new IllegalArgumentException("item must not be null");
        }
        if (!isValidPeriod(startDate, endDate)) {
            throw new IllegalArgumentException("start and end date must not be null, and end must not be before start");
        }
        this.item = item;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    /**
     * Rule shared by {@link Availability} and {@link Booking}: both dates exist
     * and the end is not before the start. Start and end on the same day is fine.
     */
    public static boolean isValidPeriod(LocalDate startDate, LocalDate endDate) {
        return startDate != null && endDate != null && !endDate.isBefore(startDate);
    }

    public Long getId() {
        return id;
    }

    public Item getItem() {
        return item;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    /** Same id, same row. See {@link City#equals(Object)}. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Availability availability && id != null && id.equals(availability.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return Availability.class.hashCode();
    }

    @Override
    public String toString() {
        return "Availability[" + id + ", " + startDate + " - " + endDate + "]";
    }
}
