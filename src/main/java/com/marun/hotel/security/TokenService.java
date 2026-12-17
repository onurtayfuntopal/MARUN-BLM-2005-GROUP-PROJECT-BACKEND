package com.marun.hotel.security;

import com.marun.hotel.domain.common.DomainException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * Access token (JWT) üretir ve doğrular; refresh token değerlerini üretir ve hash'ler.
 *
 * <p>Access token'da yalnızca kullanıcı kimliği ve süre bilgisi vardır. Roller token'a yazılmaz; her istekte
 * veritabanından okunur, böylece geri alınan yetki token'ın süresini beklemeden düşer.
 */
@Component
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final SecurityProperties properties;

    public TokenService(JwtEncoder encoder, JwtDecoder decoder, SecurityProperties properties) {
        this.encoder = encoder;
        this.decoder = decoder;
        this.properties = properties;
    }

    public AccessToken issueAccessToken(UUID userId, Instant now) {
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new AccessToken(value, expiresAt);
    }

    /** İmzası, yayıncısı ve süresi geçerliyse kullanıcı kimliğini döner. */
    public UUID verifyAccessToken(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            return UUID.fromString(jwt.getSubject());
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw new DomainException(DomainException.UNAUTHENTICATED, "Oturum geçersiz veya süresi dolmuş");
        }
    }

    /** 256 bit rastgele, URL'de güvenli refresh token. */
    public String newRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Veritabanında saklanan değer. Token zaten yüksek entropili olduğu için tuzsuz SHA-256 yeterlidir ve
     * hash'le arama yapılabilir.
     */
    public String hashRefreshToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public java.time.Duration refreshTokenTtl() {
        return properties.refreshTokenTtl();
    }
}
