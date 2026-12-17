package com.marun.hotel.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.Role;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Yetki matrisinin (docs/phases/04-security.md) her hücresi.
 *
 * <p>Zincir A'nın A1 ve A2 otelleri, zincir B'nin B1 oteli var. Personel A zincirinde, A1 otelinde çalışır.
 * Hücre değerleri dokümandaki gibidir: ✅ her yerde, Z kendi zinciri, O atandığı otel, K kendi kaydı, – yetki yok.
 */
class AccessPolicyTests {

    private static final UUID CHAIN_A = UUID.randomUUID();
    private static final UUID CHAIN_B = UUID.randomUUID();
    private static final UUID HOTEL_A1 = UUID.randomUUID();
    private static final UUID HOTEL_A2 = UUID.randomUUID();
    private static final UUID HOTEL_B1 = UUID.randomUUID();
    private static final UUID CUSTOMER_ID = UUID.randomUUID();

    private static final CurrentUser SUPER = user(UUID.randomUUID(), Grant.superAdmin());
    private static final CurrentUser CHAIN_ADMIN = user(UUID.randomUUID(), Grant.chainAdmin(CHAIN_A));
    private static final CurrentUser MANAGER = user(UUID.randomUUID(), Grant.hotelManager(CHAIN_A, HOTEL_A1));
    private static final CurrentUser RECEPTIONIST = user(UUID.randomUUID(), Grant.receptionist(CHAIN_A, HOTEL_A1));
    private static final CurrentUser CUSTOMER = user(CUSTOMER_ID, Grant.customer());

    private final AccessPolicy policy = new AccessPolicy();

    static Stream<Arguments> matrix() {
        String[][] rows = {
                // izin                 SA   CA   HM   RC   CU
                {"CHAIN_CREATE",       "✅", "–", "–", "–", "–"},
                {"CHAIN_EDIT",         "✅", "Z", "–", "–", "–"},
                {"HOTEL_CREATE",       "✅", "Z", "–", "–", "–"},
                {"HOTEL_EDIT",         "✅", "Z", "O", "–", "–"},
                {"ROOM_MAINTENANCE",   "✅", "Z", "O", "O", "–"},
                {"CHAIN_PRICING",      "✅", "Z", "–", "–", "–"},
                {"HOTEL_PRICING",      "✅", "Z", "O", "–", "–"},
                {"GUEST_MANAGE",       "✅", "Z", "O", "O", "–"},
                {"RESERVATION_MANAGE", "✅", "Z", "O", "O", "K"},
                {"FRONT_DESK",         "✅", "Z", "O", "O", "–"},
                {"HOTEL_REPORT",       "✅", "Z", "O", "–", "–"},
                {"CHAIN_REPORT",       "✅", "Z", "–", "–", "–"},
        };
        CurrentUser[] actors = {SUPER, CHAIN_ADMIN, MANAGER, RECEPTIONIST, CUSTOMER};
        String[] names = {"SUPER_ADMIN", "CHAIN_ADMIN", "HOTEL_MANAGER", "RECEPTIONIST", "CUSTOMER"};
        Stream.Builder<Arguments> cases = Stream.builder();
        for (String[] row : rows) {
            for (int i = 0; i < actors.length; i++) {
                cases.add(Arguments.of(Permission.valueOf(row[0]), names[i], actors[i], row[i + 1]));
            }
        }
        return cases.build();
    }

    @ParameterizedTest(name = "{0} / {1} = {3}")
    @MethodSource("matrix")
    void everyCellOfTheMatrix(Permission permission, String role, CurrentUser actor, String cell) {
        Target inScope = inScope(permission);
        Target outOfScope = outOfScope(permission);

        if (cell.equals("–")) {
            assertThat(policy.can(actor, permission, inScope)).isFalse();
            assertThatThrownBy(() -> policy.require(actor, permission, inScope))
                    .hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
            return;
        }
        assertThatCode(() -> policy.require(actor, permission, inScope)).doesNotThrowAnyException();
        if (cell.equals("✅")) {
            if (outOfScope != null) {
                assertThat(policy.can(actor, permission, outOfScope)).isTrue();
            }
        } else {
            assertThatThrownBy(() -> policy.require(actor, permission, outOfScope))
                    .as("kapsam dışı kayıt görünmez")
                    .hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
        }
    }

    @Test
    void chainAdminCoversEveryHotelOfItsChainButManagerOnlyItsOwn() {
        Target otherHotelSameChain = Target.hotel(CHAIN_A, HOTEL_A2);

        assertThat(policy.can(CHAIN_ADMIN, Permission.HOTEL_EDIT, otherHotelSameChain)).isTrue();
        assertThat(policy.can(MANAGER, Permission.HOTEL_EDIT, otherHotelSameChain)).isFalse();
        assertThat(policy.can(RECEPTIONIST, Permission.FRONT_DESK, otherHotelSameChain)).isFalse();
    }

    @Test
    void hotelStaffSeeGuestsOfTheirChainButReservationsOnlyOfTheirHotel() {
        assertThat(policy.can(RECEPTIONIST, Permission.GUEST_MANAGE, Target.chain(CHAIN_A))).isTrue();
        assertThat(policy.can(RECEPTIONIST, Permission.RESERVATION_MANAGE,
                Target.reservation(CHAIN_A, HOTEL_A2, CUSTOMER_ID))).isFalse();
    }

    @Test
    void customerSeesOnlyOwnReservations() {
        assertThat(policy.can(CUSTOMER, Permission.RESERVATION_MANAGE,
                Target.reservation(CHAIN_B, HOTEL_B1, CUSTOMER_ID))).isTrue();
        assertThat(policy.can(CUSTOMER, Permission.RESERVATION_MANAGE,
                Target.reservation(CHAIN_A, HOTEL_A1, UUID.randomUUID()))).isFalse();
        assertThat(policy.can(CUSTOMER, Permission.RESERVATION_MANAGE,
                Target.reservation(CHAIN_A, HOTEL_A1, null))).as("hesapsız misafirin rezervasyonu").isFalse();
    }

    @Test
    void userWithSeveralRolesGetsTheUnion() {
        CurrentUser both = new CurrentUser(UUID.randomUUID(), "iki@test.example", false,
                List.of(Grant.receptionist(CHAIN_A, HOTEL_A1), Grant.hotelManager(CHAIN_B, HOTEL_B1)));

        assertThat(policy.can(both, Permission.HOTEL_EDIT, Target.hotel(CHAIN_B, HOTEL_B1))).isTrue();
        assertThat(policy.can(both, Permission.HOTEL_EDIT, Target.hotel(CHAIN_A, HOTEL_A1))).isFalse();
        assertThat(policy.can(both, Permission.FRONT_DESK, Target.hotel(CHAIN_A, HOTEL_A1))).isTrue();
    }

    @Test
    void userWithoutRolesCanDoNothing() {
        CurrentUser nobody = new CurrentUser(UUID.randomUUID(), "yok@test.example", false, List.of());

        assertThatThrownBy(() -> policy.require(nobody, Permission.HOTEL_EDIT, Target.hotel(CHAIN_A, HOTEL_A1)))
                .hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
        assertThat(policy.visibility(nobody, Permission.RESERVATION_MANAGE).isEmpty()).isTrue();
    }

    @Test
    void visibilityFiltersListsByScope() {
        assertThat(policy.visibility(SUPER, Permission.HOTEL_REPORT).all()).isTrue();
        assertThat(policy.visibility(CHAIN_ADMIN, Permission.RESERVATION_MANAGE).chainIds()).containsExactly(CHAIN_A);
        assertThat(policy.visibility(MANAGER, Permission.RESERVATION_MANAGE).hotelIds()).containsExactly(HOTEL_A1);
        assertThat(policy.visibility(RECEPTIONIST, Permission.GUEST_MANAGE).chainIds()).containsExactly(CHAIN_A);
        assertThat(policy.visibility(RECEPTIONIST, Permission.HOTEL_REPORT).isEmpty()).isTrue();
        assertThat(policy.visibility(CUSTOMER, Permission.RESERVATION_MANAGE).ownerUserId()).isEqualTo(CUSTOMER_ID);
    }

    @Test
    void rejectsTargetOfWrongLevel() {
        assertThatThrownBy(() -> policy.can(SUPER, Permission.HOTEL_EDIT, Target.chain(CHAIN_A)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- Rol verme: "Kim Kime Rol Verebilir" tablosu ---

    @ParameterizedTest(name = "{0} -> {1} @ {2} = {3}")
    @CsvSource({
            "SUPER_ADMIN,   SUPER_ADMIN,   SYSTEM, OK",
            "SUPER_ADMIN,   CHAIN_ADMIN,   B,      OK",
            "SUPER_ADMIN,   RECEPTIONIST,  B1,     OK",
            "CHAIN_ADMIN,   HOTEL_MANAGER, A2,     OK",
            "CHAIN_ADMIN,   RECEPTIONIST,  A1,     OK",
            "CHAIN_ADMIN,   HOTEL_MANAGER, B1,     NOT_FOUND",
            "CHAIN_ADMIN,   CHAIN_ADMIN,   A,      FORBIDDEN",
            "CHAIN_ADMIN,   SUPER_ADMIN,   SYSTEM, FORBIDDEN",
            "HOTEL_MANAGER, RECEPTIONIST,  A1,     OK",
            "HOTEL_MANAGER, RECEPTIONIST,  A2,     NOT_FOUND",
            "HOTEL_MANAGER, HOTEL_MANAGER, A1,     FORBIDDEN",
            "RECEPTIONIST,  RECEPTIONIST,  A1,     FORBIDDEN",
            "CUSTOMER,      RECEPTIONIST,  A1,     FORBIDDEN"
    })
    void grantRules(String actorRole, Role role, String scope, String expected) {
        CurrentUser actor = switch (actorRole) {
            case "SUPER_ADMIN" -> SUPER;
            case "CHAIN_ADMIN" -> CHAIN_ADMIN;
            case "HOTEL_MANAGER" -> MANAGER;
            case "RECEPTIONIST" -> RECEPTIONIST;
            default -> CUSTOMER;
        };
        Target target = switch (scope) {
            case "SYSTEM" -> Target.system();
            case "A" -> Target.chain(CHAIN_A);
            case "B" -> Target.chain(CHAIN_B);
            case "A1" -> Target.hotel(CHAIN_A, HOTEL_A1);
            case "A2" -> Target.hotel(CHAIN_A, HOTEL_A2);
            default -> Target.hotel(CHAIN_B, HOTEL_B1);
        };

        if (expected.equals("OK")) {
            assertThatCode(() -> policy.requireGrant(actor, role, target)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> policy.requireGrant(actor, role, target))
                    .hasFieldOrPropertyWithValue("code", expected);
        }
    }

    @Test
    void customerRoleIsNeverGranted() {
        assertThatThrownBy(() -> policy.requireGrant(SUPER, Role.CUSTOMER, Target.system()))
                .hasFieldOrPropertyWithValue("code", DomainException.VALIDATION_FAILED);
    }

    private static Target inScope(Permission permission) {
        return switch (permission.level()) {
            case SYSTEM -> Target.system();
            case CHAIN -> Target.chain(CHAIN_A);
            case HOTEL -> Target.reservation(CHAIN_A, HOTEL_A1, CUSTOMER_ID);
        };
    }

    private static Target outOfScope(Permission permission) {
        return switch (permission.level()) {
            case SYSTEM -> null;
            case CHAIN -> Target.chain(CHAIN_B);
            case HOTEL -> Target.reservation(CHAIN_B, HOTEL_B1, UUID.randomUUID());
        };
    }

    private static CurrentUser user(UUID id, Grant grant) {
        return new CurrentUser(id, "kullanici@test.example", false, List.of(grant));
    }
}
