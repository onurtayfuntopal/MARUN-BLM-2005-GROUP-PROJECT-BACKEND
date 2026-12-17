package com.marun.hotel.security;

import java.util.Objects;
import java.util.UUID;

/**
 * Yetkisi sorulan kaynağın kapsamı. Servis, kaynağı veritabanından okuduktan sonra oluşturur.
 *
 * @param ownerUserId rezervasyonlarda müşterinin hesabı; müşteri yalnızca kendisininkine erişir
 */
public record Target(UUID chainId, UUID hotelId, UUID ownerUserId) {

    public static Target system() {
        return new Target(null, null, null);
    }

    public static Target chain(UUID chainId) {
        return new Target(Objects.requireNonNull(chainId), null, null);
    }

    public static Target hotel(UUID chainId, UUID hotelId) {
        return new Target(Objects.requireNonNull(chainId), Objects.requireNonNull(hotelId), null);
    }

    public static Target reservation(UUID chainId, UUID hotelId, UUID ownerUserId) {
        return new Target(Objects.requireNonNull(chainId), Objects.requireNonNull(hotelId), ownerUserId);
    }
}
