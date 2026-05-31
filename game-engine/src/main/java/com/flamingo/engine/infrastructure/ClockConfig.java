package com.flamingo.engine.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * A single injectable {@link Clock} so move timestamps are deterministic under test (a fixed Clock)
 * instead of reaching for {@code Instant.now()} inside the domain.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
