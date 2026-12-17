package com.marun.hotel.security;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.Role;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * "Bu kullanıcı bu kaynakta bu işlemi yapabilir mi?" sorusunun tek cevabı. Her servis metodu işe başlamadan
 * çağırır.
 *
 * <p>Rolü işleme hiç uygun olmayan kullanıcı {@code FORBIDDEN} (403) alır. Rolü uygun ama kaynak kapsamı
 * dışındaysa {@code NOT_FOUND} (404) alır; böylece başka otelin kaydının varlığı sızmaz.
 */
@Component
public class AccessPolicy {

    public boolean can(CurrentUser user, Permission permission, Target target) {
        checkLevel(permission, target);
        return user.grants().stream()
                .anyMatch(g -> permission.allows(g.role()) && covers(g, user, target));
    }

    public void require(CurrentUser user, Permission permission, Target target) {
        if (can(user, permission, target)) {
            return;
        }
        boolean roleFits = user.grants().stream().anyMatch(g -> permission.allows(g.role()));
        throw roleFits ? DomainException.notFound("Kayıt") : forbidden();
    }

    /** Liste sorguları için: kullanıcının bu işlemle görebileceği kapsam. */
    public Visibility visibility(CurrentUser user, Permission permission) {
        Set<UUID> chains = new HashSet<>();
        Set<UUID> hotels = new HashSet<>();
        UUID owner = null;
        for (Grant g : user.grants()) {
            if (!permission.allows(g.role())) {
                continue;
            }
            switch (g.role()) {
                case SUPER_ADMIN -> {
                    return new Visibility(true, Set.of(), Set.of(), null);
                }
                case CHAIN_ADMIN -> chains.add(g.chainId());
                case HOTEL_MANAGER, RECEPTIONIST -> {
                    // Misafir kayıtları zincir düzeyindedir: otel personeli otelinin zincirini görür.
                    if (permission.level() == Permission.Level.CHAIN) {
                        chains.add(g.chainId());
                    } else {
                        hotels.add(g.hotelId());
                    }
                }
                case CUSTOMER -> owner = user.id();
            }
        }
        return new Visibility(false, Set.copyOf(chains), Set.copyOf(hotels), owner);
    }

    // --- Rol verme ---

    /** Rolü verebilecek ya da geri alabilecek mi? Kurallar: docs/phases/04-security.md, "Kim Kime Rol Verebilir". */
    public boolean canGrant(CurrentUser user, Role role, Target target) {
        return user.grants().stream().anyMatch(g -> grantable(g.role()).contains(role) && covers(g, user, target));
    }

    public void requireGrant(CurrentUser user, Role role, Target target) {
        if (role == Role.CUSTOMER) {
            throw DomainException.invalid("Müşteri rolü yalnızca kayıtla verilir");
        }
        checkGrantTarget(role, target);
        if (canGrant(user, role, target)) {
            return;
        }
        boolean roleFits = user.grants().stream().anyMatch(g -> grantable(g.role()).contains(role));
        throw roleFits ? DomainException.notFound("Kayıt") : forbidden();
    }

    private static Set<Role> grantable(Role role) {
        return switch (role) {
            case SUPER_ADMIN -> EnumSet.of(Role.SUPER_ADMIN, Role.CHAIN_ADMIN, Role.HOTEL_MANAGER, Role.RECEPTIONIST);
            case CHAIN_ADMIN -> EnumSet.of(Role.HOTEL_MANAGER, Role.RECEPTIONIST);
            case HOTEL_MANAGER -> EnumSet.of(Role.RECEPTIONIST);
            case RECEPTIONIST, CUSTOMER -> EnumSet.noneOf(Role.class);
        };
    }

    private static void checkGrantTarget(Role role, Target target) {
        boolean ok = switch (role.scope()) {
            case SYSTEM -> target.chainId() == null && target.hotelId() == null;
            case CHAIN -> target.chainId() != null && target.hotelId() == null;
            case HOTEL -> target.chainId() != null && target.hotelId() != null;
        };
        if (!ok) {
            throw new IllegalArgumentException(role + " rolü için kapsam uyumsuz: " + target);
        }
    }

    // --- Kapsam ---

    private static boolean covers(Grant grant, CurrentUser user, Target target) {
        return switch (grant.role()) {
            case SUPER_ADMIN -> true;
            case CHAIN_ADMIN -> target.chainId() != null && target.chainId().equals(grant.chainId());
            case HOTEL_MANAGER, RECEPTIONIST -> target.hotelId() != null
                    ? target.hotelId().equals(grant.hotelId())
                    : target.chainId() != null && target.chainId().equals(grant.chainId());
            case CUSTOMER -> target.ownerUserId() != null && target.ownerUserId().equals(user.id());
        };
    }

    private static void checkLevel(Permission permission, Target target) {
        boolean ok = switch (permission.level()) {
            case SYSTEM -> true;
            case CHAIN -> target.chainId() != null;
            case HOTEL -> target.hotelId() != null;
        };
        if (!ok) {
            throw new IllegalArgumentException(permission + " için " + permission.level() + " kapsamı gerekir");
        }
    }

    private static DomainException forbidden() {
        return new DomainException(DomainException.FORBIDDEN, "Bu işlem için yetkiniz yok");
    }
}
