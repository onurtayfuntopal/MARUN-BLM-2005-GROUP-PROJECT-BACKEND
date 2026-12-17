package com.marun.hotel.security;

import com.marun.hotel.domain.identity.Role;
import java.util.EnumSet;
import java.util.Set;

/**
 * Yetki matrisinin satırları (docs/phases/04-security.md). {@code SUPER_ADMIN} her işlemi yapabilir.
 * Seviye, işlemin hangi kaynağa uygulandığını gösterir.
 */
public enum Permission {

    CHAIN_CREATE(Level.SYSTEM),
    CHAIN_EDIT(Level.CHAIN, Role.CHAIN_ADMIN),
    HOTEL_CREATE(Level.CHAIN, Role.CHAIN_ADMIN),
    /** Otel bilgisi, oda, oda tipi ve görseller. */
    HOTEL_EDIT(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER),
    ROOM_MAINTENANCE(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER, Role.RECEPTIONIST),
    CHAIN_PRICING(Level.CHAIN, Role.CHAIN_ADMIN),
    HOTEL_PRICING(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER),
    /** Misafir kayıtları zincire aittir; otel personeli kendi zincirindekileri görür. */
    GUEST_MANAGE(Level.CHAIN, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER, Role.RECEPTIONIST),
    /** Müşteri yalnızca kendi rezervasyonunu. */
    RESERVATION_MANAGE(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER, Role.RECEPTIONIST, Role.CUSTOMER),
    /** Check-in, check-out, no-show. */
    FRONT_DESK(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER, Role.RECEPTIONIST),
    HOTEL_REPORT(Level.HOTEL, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER),
    CHAIN_REPORT(Level.CHAIN, Role.CHAIN_ADMIN);

    public enum Level {
        SYSTEM,
        CHAIN,
        HOTEL
    }

    private final Level level;
    private final Set<Role> roles;

    Permission(Level level, Role... roles) {
        this.level = level;
        this.roles = EnumSet.of(Role.SUPER_ADMIN, roles);
    }

    public Level level() {
        return level;
    }

    public boolean allows(Role role) {
        return roles.contains(role);
    }
}
