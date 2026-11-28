package it.unicas.se.affittalo;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Root of the Spring configuration.
 *
 * <p>{@code @SpringBootApplication} tells Spring to scan this package and all
 * its sub-packages for entities, repositories and services. That is why it sits
 * in the root package {@code it.unicas.se.affittalo}: every class of the project
 * lives below it.
 *
 * <p>There is no {@code main} here on purpose: the program is started by the
 * JavaFX application, which will create the Spring context with
 * {@code new SpringApplicationBuilder(AffittaloApplication.class)} (as Lab 04
 * did in {@code PersistenceBootstrap}). The tests use this class too, to find
 * the configuration.
 */
@SpringBootApplication
public class AffittaloApplication {
}
