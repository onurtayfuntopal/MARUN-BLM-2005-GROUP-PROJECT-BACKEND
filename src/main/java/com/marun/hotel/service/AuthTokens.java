package com.marun.hotel.service;

import java.time.Instant;

/**
 * Giriş ve yenileme sonucu. Faz 6'da yanıt gövdesinde döner; Next.js bunları HttpOnly çerezde saklar.
 *
 * @param mustChangePassword geçici şifreli hesap: önce şifre değiştirilmeli
 */
public record AuthTokens(String accessToken, Instant accessTokenExpiresAt, String refreshToken,
                         Instant refreshTokenExpiresAt, boolean mustChangePassword) {

    /** Token değerleri loglara düşmesin. */
    @Override
    public String toString() {
        return "AuthTokens[accessTokenExpiresAt=" + accessTokenExpiresAt + ", refreshTokenExpiresAt="
                + refreshTokenExpiresAt + ", mustChangePassword=" + mustChangePassword + "]";
    }
}
