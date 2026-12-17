package com.marun.hotel.security;

import com.marun.hotel.domain.identity.Role;
import java.util.UUID;

/**
 * Kullanıcının bir rol ataması, kapsamıyla. Otel rollerinde {@code chainId} otelin zinciridir; böylece otel
 * personelinin zincir düzeyindeki misafir kayıtlarına erişimi kontrol edilebilir.
 */
public record Grant(Role role, UUID chainId, UUID hotelId) {

    public static Grant superAdmin() {
        return new Grant(Role.SUPER_ADMIN, null, null);
    }

    public static Grant customer() {
        return new Grant(Role.CUSTOMER, null, null);
    }

    public static Grant chainAdmin(UUID chainId) {
        return new Grant(Role.CHAIN_ADMIN, chainId, null);
    }

    public static Grant hotelManager(UUID chainId, UUID hotelId) {
        return new Grant(Role.HOTEL_MANAGER, chainId, hotelId);
    }

    public static Grant receptionist(UUID chainId, UUID hotelId) {
        return new Grant(Role.RECEPTIONIST, chainId, hotelId);
    }
}
