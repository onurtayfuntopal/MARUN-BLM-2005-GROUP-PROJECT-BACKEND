package com.marun.hotel.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenServiceTests {

    private static final Instant NOW = Instant.parse("2027-06-01T09:00:00Z");
    private static final String SECRET = "test-jwt-secret-only-for-tests-0123456789";

    @Test
    void issuedTokenIsValidForFifteenMinutes() {
        UUID userId = UUID.randomUUID();
        AccessToken token = service(SECRET, NOW).issueAccessToken(userId, NOW);

        assertThat(token.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(service(SECRET, NOW.plus(Duration.ofMinutes(14))).verifyAccessToken(token.value()))
                .isEqualTo(userId);
        assertThatThrownBy(() -> service(SECRET, NOW.plus(Duration.ofMinutes(15)).plusSeconds(1))
                .verifyAccessToken(token.value()))
                .hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
    }

    @Test
    void rejectsTamperedOrForeignTokens() {
        TokenService verifier = service(SECRET, NOW);
        String token = verifier.issueAccessToken(UUID.randomUUID(), NOW).value();
        String[] parts = token.split("\\.");
        String otherPayload = verifier.issueAccessToken(UUID.randomUUID(), NOW).value().split("\\.")[1];
        String tampered = parts[0] + "." + otherPayload + "." + parts[2];

        assertThatThrownBy(() -> verifier.verifyAccessToken(tampered)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service("another-secret-of-at-least-32-characters!!", NOW).verifyAccessToken(token))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken("abc")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken(null)).isInstanceOf(DomainException.class);
    }

    @Test
    void refreshTokensAreRandomAndStoredOnlyAsHash() {
        TokenService tokens = service(SECRET, NOW);
        String first = tokens.newRefreshToken();
        String second = tokens.newRefreshToken();

        assertThat(first).isNotEqualTo(second).hasSize(43);
        assertThat(tokens.hashRefreshToken(first)).hasSize(64).isEqualTo(tokens.hashRefreshToken(first))
                .doesNotContain(first);
    }

    @Test
    void secretsAreNotPrinted() {
        assertThat(properties(SECRET).toString()).doesNotContain(SECRET);
        assertThat(new AccessToken("gizli-deger", NOW).toString()).doesNotContain("gizli-deger");
    }

    private static TokenService service(String secret, Instant now) {
        SecurityProperties properties = properties(secret);
        SecurityBeans beans = new SecurityBeans();
        return new TokenService(beans.jwtEncoder(properties),
                beans.jwtDecoder(properties, Clock.fixed(now, ZoneOffset.UTC)), properties);
    }

    private static SecurityProperties properties(String secret) {
        return new SecurityProperties(secret, "marun-hotel", Duration.ofMinutes(15), Duration.ofDays(7), null, null);
    }
}
