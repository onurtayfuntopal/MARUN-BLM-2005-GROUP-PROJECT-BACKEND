package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.RefreshToken;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.RefreshTokenRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessToken;
import com.marun.hotel.security.LoginAttemptLimiter;
import com.marun.hotel.security.PasswordPolicy;
import com.marun.hotel.security.TokenService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giriş, token yenileme ve çıkış.
 *
 * <p>Refresh token her kullanımda iptal edilip yenisi verilir. İptal edilmiş bir token tekrar gelirse token
 * çalınmış sayılır ve kullanıcının bütün oturumları kapatılır. Bu iptaller hata fırlatılsa da kalıcı olmalıdır;
 * bu yüzden {@link DomainException} transaction'ı geri aldırmaz.
 */
@Service
@Transactional(noRollbackFor = DomainException.class)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String BAD_CREDENTIALS = "E-posta veya şifre hatalı";

    private final UserAccountRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordPolicy passwords;
    private final TokenService tokens;
    private final LoginAttemptLimiter limiter;
    private final Clock clock;

    public AuthService(UserAccountRepository users, RefreshTokenRepository refreshTokens, PasswordPolicy passwords,
                       TokenService tokens, LoginAttemptLimiter limiter, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
        this.tokens = tokens;
        this.limiter = limiter;
        this.clock = clock;
    }

    /**
     * Hatalı girişte e-postanın kayıtlı olup olmadığı belli edilmez: aynı mesaj, aynı süre (kullanıcı yoksa da
     * BCrypt karşılaştırması yapılır).
     *
     * @param clientKey deneme sınırının anahtarı; Faz 6'da istemcinin IP adresi
     */
    public AuthTokens login(String email, String password, String clientKey) {
        Instant now = clock.instant();
        if (limiter.isBlocked(clientKey, now)) {
            throw new DomainException(DomainException.TOO_MANY_ATTEMPTS,
                    "Çok fazla hatalı deneme. Lütfen biraz sonra tekrar deneyin");
        }
        Optional<UserAccount> account = email == null ? Optional.empty() : users.findByEmail(email.strip());
        boolean valid = account.map(u -> passwords.matches(password, u.getPasswordHash()))
                .orElseGet(() -> passwords.matchesNothing(password));
        if (!valid || !account.get().isActive()) {
            limiter.recordFailure(clientKey, now);
            log.info("Başarısız giriş denemesi (istemci: {})", clientKey);
            throw new DomainException(DomainException.UNAUTHENTICATED, BAD_CREDENTIALS);
        }
        limiter.reset(clientKey);
        return issue(account.get(), now);
    }

    public AuthTokens refresh(String refreshToken) {
        Instant now = clock.instant();
        RefreshToken stored = refreshTokens.findByTokenHashForUpdate(hash(refreshToken))
                .orElseThrow(AuthService::invalidSession);
        UserAccount user = stored.getUser();
        if (stored.isRevoked()) {
            log.warn("İptal edilmiş refresh token tekrar kullanıldı; kullanıcının tüm oturumları kapatıldı: {}",
                    user.getId());
            revokeAll(user.getId(), now);
            throw invalidSession();
        }
        if (!stored.isUsable(now) || !user.isActive()) {
            stored.revoke(now);
            throw invalidSession();
        }
        stored.revoke(now);
        return issue(user, now);
    }

    /** Verilen oturumu kapatır. Bilinmeyen veya zaten kapalı token sessizce yok sayılır. */
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(tokens.hashRefreshToken(refreshToken))
                .ifPresent(t -> t.revoke(clock.instant()));
    }

    /** Kullanıcının bütün oturumlarını kapatır (şifre değişince, hesap kapatılınca). */
    public void revokeAll(UUID userId, Instant now) {
        refreshTokens.findByUserIdAndRevokedAtIsNull(userId).forEach(t -> t.revoke(now));
    }

    private AuthTokens issue(UserAccount user, Instant now) {
        AccessToken access = tokens.issueAccessToken(user.getId(), now);
        String refresh = tokens.newRefreshToken();
        Instant refreshExpiresAt = now.plus(tokens.refreshTokenTtl());
        refreshTokens.save(new RefreshToken(user, tokens.hashRefreshToken(refresh), refreshExpiresAt));
        return new AuthTokens(access.value(), access.expiresAt(), refresh, refreshExpiresAt,
                user.isMustChangePassword());
    }

    private String hash(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw invalidSession();
        }
        return tokens.hashRefreshToken(refreshToken);
    }

    private static DomainException invalidSession() {
        return new DomainException(DomainException.UNAUTHENTICATED, "Oturum geçersiz veya süresi dolmuş");
    }
}
