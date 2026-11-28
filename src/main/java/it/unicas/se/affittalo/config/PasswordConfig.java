package it.unicas.se.affittalo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Declares the password encoder as a Spring bean.
 *
 * <p>The service depends on the {@link PasswordEncoder} interface, not on
 * BCrypt directly: the algorithm is chosen here, in one place. The login
 * service will inject the same bean and call {@code matches(...)}.
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Default strength 10: 2^10 rounds, about 0.1 s per hash. Slow on
        // purpose, so that guessing passwords from a stolen hash is expensive.
        return new BCryptPasswordEncoder();
    }
}
