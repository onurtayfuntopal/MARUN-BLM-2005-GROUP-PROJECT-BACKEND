package com.marun.hotel.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Kimlik doğrulama ayarları.
 *
 * @param jwtSecret          access token imza anahtarı; HS256 için en az 32 bayt
 * @param superAdminEmail    sistemde hiç süper admin yoksa açılışta oluşturulacak hesap (isteğe bağlı)
 * @param superAdminPassword o hesabın şifresi (isteğe bağlı)
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
        @NotBlank @Size(min = 32, message = "JWT_SECRET en az 32 karakter olmalı") String jwtSecret,
        @NotBlank @DefaultValue("marun-hotel") String issuer,
        @NotNull @DefaultValue("15m") Duration accessTokenTtl,
        @NotNull @DefaultValue("7d") Duration refreshTokenTtl,
        String superAdminEmail,
        String superAdminPassword) {

    /** Gizli değerler loglara ve hata mesajlarına düşmesin. */
    @Override
    public String toString() {
        return "SecurityProperties[issuer=" + issuer + ", accessTokenTtl=" + accessTokenTtl + ", refreshTokenTtl="
                + refreshTokenTtl + ", superAdminEmail=" + superAdminEmail + "]";
    }
}
