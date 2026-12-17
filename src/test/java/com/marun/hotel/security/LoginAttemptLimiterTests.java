package com.marun.hotel.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTests {

    private static final Instant NOW = Instant.parse("2027-06-01T09:00:00Z");

    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter();

    @Test
    void blocksAfterFiveFailuresWithinFifteenMinutes() {
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("10.0.0.1", NOW.plus(Duration.ofMinutes(i)));
        }
        assertThat(limiter.isBlocked("10.0.0.1", NOW.plus(Duration.ofMinutes(4)))).isFalse();

        limiter.recordFailure("10.0.0.1", NOW.plus(Duration.ofMinutes(4)));

        assertThat(limiter.isBlocked("10.0.0.1", NOW.plus(Duration.ofMinutes(5)))).isTrue();
        assertThat(limiter.isBlocked("10.0.0.2", NOW.plus(Duration.ofMinutes(5)))).as("başka istemci").isFalse();
        assertThat(limiter.isBlocked("10.0.0.1", NOW.plus(Duration.ofMinutes(15)))).as("ilk deneme düştü").isFalse();
    }

    @Test
    void successfulLoginResetsTheCounter() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("10.0.0.1", NOW);
        }
        limiter.reset("10.0.0.1");

        assertThat(limiter.isBlocked("10.0.0.1", NOW)).isFalse();
    }

    @Test
    void evictsOldEntries() {
        limiter.recordFailure("10.0.0.1", NOW);
        limiter.evictExpired(NOW.plus(Duration.ofMinutes(16)));

        assertThat(limiter.isBlocked("10.0.0.1", NOW.plus(Duration.ofMinutes(16)))).isFalse();
    }
}
