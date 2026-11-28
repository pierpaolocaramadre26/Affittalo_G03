package it.unicas.se.affittalo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Smoke test: the whole Spring context (JPA, Hibernate, H2) starts.
 * If the pom or the properties are broken, this is the first test to fail.
 */
@SpringBootTest
@ActiveProfiles("h2")
@DisplayName("The Spring context starts on H2")
class AffittaloApplicationTest {

    @Test
    @DisplayName("contextLoads")
    void contextLoads() {
        // Nothing to check: if the context fails to start, the test fails.
    }
}
