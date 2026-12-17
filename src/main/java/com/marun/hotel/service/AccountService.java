package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.PasswordPolicy;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Hesap açma, şifre değiştirme, devre dışı bırakma. */
@Service
@Transactional
public class AccountService {

    private final UserAccountRepository users;
    private final RoleAssignmentRepository roles;
    private final PasswordPolicy passwords;
    private final ScopeResolver scopes;
    private final AccessPolicy policy;
    private final AuthService auth;
    private final Clock clock;

    public AccountService(UserAccountRepository users, RoleAssignmentRepository roles, PasswordPolicy passwords,
                          ScopeResolver scopes, AccessPolicy policy, AuthService auth, Clock clock) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.scopes = scopes;
        this.policy = policy;
        this.auth = auth;
        this.clock = clock;
    }

    /** Hesap bilgisi ve bütün rolleri. */
    @Transactional(readOnly = true)
    public AccountViews.AccountProfile profile(UUID userId) {
        UserAccount user = activeUser(userId);
        return AccountViews.profile(user, roles.findWithScopeByUserId(userId));
    }

    /** Herkese açık kayıt. Her zaman yalnızca {@code CUSTOMER} rolü verilir. */
    public UserAccount registerCustomer(String email, String password, String fullName, String phone) {
        String hash = passwords.hash(password);
        UserAccount user = newAccount(email, hash, fullName, phone);
        roles.save(RoleAssignment.customer(user));
        return user;
    }

    /**
     * Personel hesabını rolüyle birlikte açar. Hesap geçici şifreyle açılır; ilk girişte değiştirilmesi zorunludur.
     * Rolü verebilecek olan, hesabı da açabilir.
     */
    public StaffAccount createStaff(CurrentUser actor, String email, String fullName, String phone, Role role,
                                    UUID scopeId) {
        ScopeResolver.Scope scope = scopes.resolve(role, scopeId);
        policy.requireGrant(actor, role, scope.target());
        String temporaryPassword = passwords.temporaryPassword();
        UserAccount user = newAccount(email, passwords.hash(temporaryPassword), fullName, phone);
        user.requirePasswordChange();
        roles.save(RoleAssignmentService.create(user, role, scope));
        return new StaffAccount(user.getId(), user.getEmail(), temporaryPassword);
    }

    /** Şifre değişince açık oturumlar kapanır; kullanıcı yeniden giriş yapar. */
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        UserAccount user = activeUser(userId);
        if (!passwords.matches(currentPassword, user.getPasswordHash())) {
            throw DomainException.invalid("Mevcut şifre hatalı");
        }
        if (passwords.matches(newPassword, user.getPasswordHash())) {
            throw DomainException.invalid("Yeni şifre eskisiyle aynı olamaz");
        }
        user.changePassword(passwords.hash(newPassword));
        auth.revokeAll(userId, clock.instant());
    }

    public UserAccount updateProfile(UUID userId, String fullName, String phone) {
        UserAccount user = activeUser(userId);
        user.changeProfile(fullName, phone);
        return user;
    }

    /** Yalnızca süper admin. Son aktif süper admin devre dışı bırakılamaz. */
    public void disable(CurrentUser actor, UUID userId) {
        requireSuperAdmin(actor);
        UserAccount user = users.findById(userId).orElseThrow(() -> DomainException.notFound("Kullanıcı"));
        if (!user.isActive()) {
            return;
        }
        boolean superAdmin = roles.findByUserId(userId).stream().anyMatch(a -> a.getRole() == Role.SUPER_ADMIN);
        if (superAdmin && roles.countActiveSuperAdmins() <= 1) {
            throw new DomainException(DomainException.LAST_SUPER_ADMIN, "Son aktif süper admin devre dışı bırakılamaz");
        }
        user.disable();
        auth.revokeAll(userId, clock.instant());
    }

    public void enable(CurrentUser actor, UUID userId) {
        requireSuperAdmin(actor);
        users.findById(userId).orElseThrow(() -> DomainException.notFound("Kullanıcı")).enable();
    }

    private UserAccount newAccount(String email, String passwordHash, String fullName, String phone) {
        UserAccount user = new UserAccount(email == null ? null : email.strip(), passwordHash, fullName);
        user.changeProfile(fullName, phone);
        if (users.findByEmail(user.getEmail()).isPresent()) {
            throw new DomainException(DomainException.EMAIL_TAKEN, "Bu e-posta adresiyle kayıtlı bir hesap var");
        }
        return users.save(user);
    }

    private UserAccount activeUser(UUID userId) {
        return users.findById(userId).filter(UserAccount::isActive)
                .orElseThrow(() -> new DomainException(DomainException.UNAUTHENTICATED, "Oturum geçersiz"));
    }

    private static void requireSuperAdmin(CurrentUser actor) {
        if (!actor.isSuperAdmin()) {
            throw new DomainException(DomainException.FORBIDDEN, "Bu işlem için yetkiniz yok");
        }
    }
}
