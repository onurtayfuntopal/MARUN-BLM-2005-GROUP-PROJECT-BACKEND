package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.CurrentUserLoader;
import com.marun.hotel.security.Grant;
import com.marun.hotel.security.PasswordPolicy;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.SecurityProperties;
import com.marun.hotel.security.Target;
import com.marun.hotel.security.TokenService;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class RoleAssignmentServiceTests {

    private static final String PASSWORD = "Gizli.Sifre-2027";

    @Autowired private RoleAssignmentService roleService;
    @Autowired private AccountService accounts;
    @Autowired private AuthService auth;
    @Autowired private TokenService tokens;
    @Autowired private CurrentUserLoader loader;
    @Autowired private AccessPolicy policy;
    @Autowired private PasswordPolicy passwords;
    @Autowired private UserAccountRepository users;
    @Autowired private RoleAssignmentRepository roles;
    @Autowired private HotelChainRepository chains;
    @Autowired private HotelRepository hotels;

    private HotelChain chainA;
    private Hotel hotelA1;
    private Hotel hotelB1;
    private CurrentUser superAdmin;

    @BeforeEach
    void createData() {
        chainA = chains.save(new HotelChain("Zincir A"));
        HotelChain chainB = chains.save(new HotelChain("Zincir B"));
        hotelA1 = hotels.save(new Hotel(chainA, "A1", "İzmir", "Konak", 4));
        hotelB1 = hotels.save(new Hotel(chainB, "B1", "Bursa", "Nilüfer", 4));
        UserAccount admin = users.save(new UserAccount("admin@test.example", passwords.hash(PASSWORD), "Admin"));
        roles.save(RoleAssignment.superAdmin(admin));
        superAdmin = loader.load(admin.getId());
    }

    @Test
    void chainAdminAppointsManagerWhoAppointsReceptionist() {
        CurrentUser chainAdmin = staff("zincir@test.example", Role.CHAIN_ADMIN, chainA.getId());
        CurrentUser manager = loader.load(accounts.createStaff(chainAdmin, "mudur@test.example", "Müdür", null,
                Role.HOTEL_MANAGER, hotelA1.getId()).userId());
        StaffAccount receptionist = accounts.createStaff(manager, "resepsiyon@test.example", "Resepsiyon", null,
                Role.RECEPTIONIST, hotelA1.getId());

        assertThat(manager.grants()).containsExactly(Grant.hotelManager(chainA.getId(), hotelA1.getId()));
        assertThat(loader.load(receptionist.userId()).grants())
                .containsExactly(Grant.receptionist(chainA.getId(), hotelA1.getId()));
    }

    @Test
    void managerOfAnotherHotelCannotTouchThisOne() {
        CurrentUser managerB = staff("mudur.b@test.example", Role.HOTEL_MANAGER, hotelB1.getId());
        UserAccount someone = accounts.registerCustomer("musteri@test.example", PASSWORD, "Müşteri", null);

        assertThatThrownBy(() -> roleService.grant(managerB, someone.getId(), Role.RECEPTIONIST, hotelA1.getId()))
                .hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
        assertThatThrownBy(() -> accounts.createStaff(managerB, "x@test.example", "X", null, Role.RECEPTIONIST,
                hotelA1.getId())).hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
        assertThat(users.findByEmail("x@test.example")).as("yetkisiz istekte hesap açılmaz").isEmpty();
        assertThat(policy.can(managerB, Permission.HOTEL_EDIT, Target.hotel(chainA.getId(), hotelA1.getId())))
                .isFalse();
    }

    @Test
    void grantIsIdempotent() {
        UserAccount someone = accounts.registerCustomer("musteri@test.example", PASSWORD, "Müşteri", null);

        RoleAssignment first = roleService.grant(superAdmin, someone.getId(), Role.RECEPTIONIST, hotelA1.getId());
        RoleAssignment second = roleService.grant(superAdmin, someone.getId(), Role.RECEPTIONIST, hotelA1.getId());

        assertThat(second).isEqualTo(first);
        assertThat(roles.findByUserId(someone.getId())).extracting(RoleAssignment::getRole)
                .containsExactlyInAnyOrder(Role.CUSTOMER, Role.RECEPTIONIST);
    }

    /** Token hâlâ geçerli; ama roller her istekte veritabanından okunduğu için yetki hemen düşer. */
    @Test
    void revokedRoleStopsWorkingWhileTokenIsStillValid() {
        StaffAccount staff = accounts.createStaff(superAdmin, "mudur@test.example", "Müdür", null,
                Role.HOTEL_MANAGER, hotelA1.getId());
        String accessToken = auth.login("mudur@test.example", staff.temporaryPassword(), "test").accessToken();
        Target hotel = Target.hotel(chainA.getId(), hotelA1.getId());
        assertThat(policy.can(loader.load(tokens.verifyAccessToken(accessToken)), Permission.HOTEL_EDIT, hotel))
                .isTrue();
        RoleAssignment assignment = roles.findByUserId(staff.userId()).getFirst();

        roleService.revoke(superAdmin, assignment.getId());

        CurrentUser afterRevoke = loader.load(tokens.verifyAccessToken(accessToken));
        assertThat(afterRevoke.grants()).isEmpty();
        assertThatThrownBy(() -> policy.require(afterRevoke, Permission.HOTEL_EDIT, hotel))
                .hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
    }

    @Test
    void receptionistCannotRevokeAndChainAdminCannotRevokeInOtherChain() {
        CurrentUser receptionist = staff("resepsiyon@test.example", Role.RECEPTIONIST, hotelA1.getId());
        CurrentUser chainAdminA = staff("zincir@test.example", Role.CHAIN_ADMIN, chainA.getId());
        CurrentUser managerB = staff("mudur.b@test.example", Role.HOTEL_MANAGER, hotelB1.getId());
        UUID managerBAssignment = roles.findByUserId(managerB.id()).getFirst().getId();

        assertThatThrownBy(() -> roleService.revoke(receptionist, managerBAssignment))
                .hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
        assertThatThrownBy(() -> roleService.revoke(chainAdminA, managerBAssignment))
                .hasFieldOrPropertyWithValue("code", DomainException.NOT_FOUND);
    }

    @Test
    void lastSuperAdminCannotBeRevokedOrDisabled() {
        RoleAssignment only = roles.findByUserId(superAdmin.id()).getFirst();

        assertThatThrownBy(() -> roleService.revoke(superAdmin, only.getId()))
                .hasFieldOrPropertyWithValue("code", DomainException.LAST_SUPER_ADMIN);
        assertThatThrownBy(() -> accounts.disable(superAdmin, superAdmin.id()))
                .hasFieldOrPropertyWithValue("code", DomainException.LAST_SUPER_ADMIN);

        StaffAccount second = accounts.createStaff(superAdmin, "admin2@test.example", "Admin 2", null,
                Role.SUPER_ADMIN, null);
        accounts.disable(superAdmin, second.userId());
        assertThatThrownBy(() -> roleService.revoke(superAdmin, only.getId()))
                .as("devre dışı admin sayılmaz")
                .hasFieldOrPropertyWithValue("code", DomainException.LAST_SUPER_ADMIN);
        accounts.enable(superAdmin, second.userId());
        roleService.revoke(superAdmin, only.getId());
        assertThat(roles.findByUserId(superAdmin.id())).isEmpty();
    }

    @Test
    void onlySuperAdminDisablesAccounts() {
        CurrentUser chainAdmin = staff("zincir@test.example", Role.CHAIN_ADMIN, chainA.getId());
        UserAccount customer = accounts.registerCustomer("musteri@test.example", PASSWORD, "Müşteri", null);

        assertThatThrownBy(() -> accounts.disable(chainAdmin, customer.getId()))
                .hasFieldOrPropertyWithValue("code", DomainException.FORBIDDEN);
    }

    @Test
    void firstSuperAdminIsCreatedFromSettingsOnlyOnce() {
        roles.deleteAll(roles.findByUserId(superAdmin.id()));
        SuperAdminInitializer initializer = new SuperAdminInitializer(users, roles, passwords,
                new SecurityProperties("x".repeat(32), "marun-hotel", Duration.ofMinutes(15), Duration.ofDays(7),
                        "ilk.admin@test.example", PASSWORD));

        initializer.run(null);
        initializer.run(null);

        UserAccount created = users.findByEmail("ilk.admin@test.example").orElseThrow();
        assertThat(roles.countByRole(Role.SUPER_ADMIN)).isEqualTo(1);
        assertThat(loader.load(created.getId()).isSuperAdmin()).isTrue();
        assertThat(auth.login("ilk.admin@test.example", PASSWORD, "test-" + UUID.randomUUID()).accessToken())
                .isNotBlank();
    }

    private CurrentUser staff(String email, Role role, UUID scopeId) {
        return loader.load(accounts.createStaff(superAdmin, email, "Personel", null, role, scopeId).userId());
    }
}
