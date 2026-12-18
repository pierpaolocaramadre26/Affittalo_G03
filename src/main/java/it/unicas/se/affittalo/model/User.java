package it.unicas.se.affittalo.model;

import java.time.LocalDateTime;

import org.hibernate.Length;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A registered user of Affittalo. The same account can both publish listings
 * (owner) and rent items (renter).
 *
 * <p>The table is called {@code users} and not {@code user} because
 * {@code USER} is a reserved word in H2 (and in standard SQL): a table with
 * that name breaks the "h2" profile and the tests.
 *
 * <p>The password is never stored: only its BCrypt hash, computed by
 * {@code UserRegistrationService}. This class does not know how to hash, and
 * it does not need to.
 */
@Entity
@Table(name = "users",
       uniqueConstraints = @UniqueConstraint(name = "uk_users_email", columnNames = "email"))
public class User {

    /** Database-generated key (AUTO_INCREMENT on MySQL). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", length = 100, nullable = false)
    private String firstName;

    @Column(name = "last_name", length = 100, nullable = false)
    private String lastName;

    /**
     * Login identifier, always stored lower-case. The UNIQUE constraint is the
     * last line of defence: if two desktop clients register the same email at
     * the same instant, both Java checks pass but the database rejects the
     * second insert.
     */
    @Column(name = "email", length = 254, nullable = false)
    private String email;

    /** BCrypt hash: always 60 characters, e.g. "$2a$10$...". */
    @Column(name = "password_hash", length = 60, nullable = false)
    private String passwordHash;

    /**
     * Reference city, chosen from the list of municipalities (user story #19,
     * criterion 2) and used for distance searches in Sprint II.
     *
     * <p>Many users live in one city: in the database this is the column
     * {@code city_id}, a foreign key to {@code cities}. {@code @ManyToOne} is
     * loaded together with the user (EAGER, the JPA default for this
     * relationship), so the GUI can read the city name without a transaction.
     */
    @ManyToOne(optional = false)
    @JoinColumn(name = "city_id", nullable = false, foreignKey = @ForeignKey(name = "fk_users_city"))
    private City city;

    @Column(name = "registered_at", nullable = false)
    private LocalDateTime registeredAt;

    /**
     * Task #210 (user story #161, criterion 1): an administrator can see and
     * delete every listing. The constructor leaves it false, so whoever
     * registers is never an administrator; the only administrator of the
     * demo data is written in utenti.csv (criterion 2).
     */
    @Column(name = "administrator", nullable = false)
    private boolean administrator;

    /**
     * Task #220 (user story #219, criteria 3 and 8): the photo shown in the
     * profile. Same column as ItemPhoto.data (@Lob, length = Length.LONG32, so
     * MySQL creates a LONGBLOB and not a 255-byte TINYBLOB), but nullable: the
     * constructor leaves it null, so whoever registers has no photo and the
     * profile shows the placeholder. Being nullable, ddl-auto=update adds the
     * column to the existing MySQL table without touching the rows.
     */
    @Lob
    @Column(name = "profile_photo", length = Length.LONG32)
    private byte[] profilePhoto;

    /** Required by JPA: Hibernate creates the object empty, then fills the fields. */
    protected User() {
    }

    public User(String firstName, String lastName, String email, String passwordHash, City city) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.city = city;
        this.registeredAt = LocalDateTime.now();
        this.administrator = false;
    }

    public Long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public City getCity() {
        return city;
    }

    public LocalDateTime getRegisteredAt() {
        return registeredAt;
    }

    public boolean isAdministrator() {
        return administrator;
    }

    /** Used only by the demo data loader (CaricatoreDatiDemo): there is no screen that makes a user an administrator. */
    public void setAdministrator(boolean administrator) {
        this.administrator = administrator;
    }

    /** The bytes of the profile photo, or null if the user has not chosen one yet. */
    public byte[] getProfilePhoto() {
        return profilePhoto;
    }

    /** Replaces the previous photo, if any: a user has only one profile photo. */
    public void setProfilePhoto(byte[] profilePhoto) {
        this.profilePhoto = profilePhoto;
    }

    /** The hash is left out on purpose, so it never ends up in a log. */
    @Override
    public String toString() {
        return "User[" + id + ", " + email + ", " + firstName + " " + lastName + ", " + city + "]";
    }
}
