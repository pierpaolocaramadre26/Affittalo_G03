package it.unicas.se.affittalo.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import it.unicas.se.affittalo.model.User;

/**
 * Data access for {@link User}.
 *
 * <p>As in Lab 04, no SQL is written by hand: Spring Data reads the method
 * names and generates the queries. {@code existsByEmail} becomes
 * "select ... from users where email = ? limit 1", {@code findByEmail} becomes
 * "select ... from users where email = ?". save, findById, delete, etc. come
 * for free from {@link JpaRepository}.
 *
 * <p>The email passed here must already be normalized (trimmed, lower-case):
 * the service takes care of that.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /** Used at registration, to refuse an email that is already taken. */
    boolean existsByEmail(String email);

    /** Used at login, to load the user and check the password hash. */
    Optional<User> findByEmail(String email);
}
