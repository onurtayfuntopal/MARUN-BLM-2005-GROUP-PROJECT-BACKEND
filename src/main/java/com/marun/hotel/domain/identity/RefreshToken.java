package com.marun.hotel.domain.identity;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.CreatedEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import java.time.Instant;

/** Oturum yenileme token'ı. Token'ın kendisi değil, yalnızca hash'i saklanır. */
@Entity
public class RefreshToken extends CreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private UserAccount user;

    private String tokenHash;
    private Instant expiresAt;
    private Instant revokedAt;

    protected RefreshToken() {
    }

    public RefreshToken(UserAccount user, String tokenHash, Instant expiresAt) {
        this.user = Checks.required(user, "Kullanıcı boş olamaz");
        this.tokenHash = Checks.text(tokenHash, 128, "Token");
        this.expiresAt = Checks.required(expiresAt, "Bitiş zamanı boş olamaz");
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isUsable(Instant now) {
        return !isRevoked() && now.isBefore(expiresAt);
    }

    public UserAccount getUser() {
        return user;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
