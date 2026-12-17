package com.marun.hotel.service;

import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import com.marun.hotel.security.Visibility;
import com.marun.hotel.security.Permission;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Target;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Personel rollerini verme ve geri alma. Geri alınan rol bir sonraki istekte etkisini kaybeder; roller token'da
 * değil veritabanında durur.
 */
@Service
@Transactional
public class RoleAssignmentService {

    private final UserAccountRepository users;
    private final RoleAssignmentRepository roles;
    private final ScopeResolver scopes;
    private final AccessPolicy policy;

    public RoleAssignmentService(UserAccountRepository users, RoleAssignmentRepository roles, ScopeResolver scopes,
                                 AccessPolicy policy) {
        this.users = users;
        this.roles = roles;
        this.scopes = scopes;
        this.policy = policy;
    }

    /**
     * @param scopeId zincir rolünde zincirin, otel rollerinde otelin kimliği; diğerlerinde boş
     * @return yeni veya zaten var olan atama
     */
    public RoleAssignment grant(CurrentUser actor, UUID userId, Role role, UUID scopeId) {
        ScopeResolver.Scope scope = scopes.resolve(role, scopeId);
        policy.requireGrant(actor, role, scope.target());
        UserAccount user = users.findById(userId).orElseThrow(() -> DomainException.notFound("Kullanıcı"));
        return roles.findByUserId(userId).stream()
                .filter(a -> sameAssignment(a, role, scope))
                .findFirst()
                .orElseGet(() -> roles.save(create(user, role, scope)));
    }

    public void revoke(CurrentUser actor, UUID assignmentId) {
        RoleAssignment assignment = roles.findWithScopeById(assignmentId)
                .orElseThrow(() -> DomainException.notFound("Rol ataması"));
        policy.requireGrant(actor, assignment.getRole(), targetOf(assignment));
        if (assignment.getRole() == Role.SUPER_ADMIN && assignment.getUser().isActive()
                && roles.countActiveSuperAdmins() <= 1) {
            throw new DomainException(DomainException.LAST_SUPER_ADMIN, "Son süper adminin rolü geri alınamaz");
        }
        roles.delete(assignment);
    }

    /** {@link #grant} ile aynı; sonucu dışarıya verilecek biçimde döner. */
    public AccountViews.RoleGrantView assign(CurrentUser actor, UUID userId, Role role, UUID scopeId) {
        return AccountViews.role(grant(actor, userId, role, scopeId));
    }

    /** Rol ataması bu kullanıcıya ait değilse bulunamaz. */
    public void revoke(CurrentUser actor, UUID userId, UUID assignmentId) {
        RoleAssignment assignment = roles.findWithScopeById(assignmentId)
                .filter(a -> a.getUser().getId().equals(userId))
                .orElseThrow(() -> DomainException.notFound("Rol ataması"));
        revoke(actor, assignment.getId());
    }

    /**
     * Kapsamdaki personel ve rolleri (otel müdürü ve üstü). Kullanıcının yalnızca kapsamdaki rolleri görünür;
     * müşteri hesapları listelenmez.
     */
    @Transactional(readOnly = true)
    public List<AccountViews.AccountProfile> listStaff(CurrentUser actor) {
        Visibility visible = policy.visibility(actor, Permission.HOTEL_EDIT);
        if (visible.isEmpty()) {
            throw new DomainException(DomainException.FORBIDDEN, "Bu işlem için yetkiniz yok");
        }
        Map<UserAccount, List<RoleAssignment>> byUser = new LinkedHashMap<>();
        roles.findStaffInScope(visible.all(), HotelService.nonEmpty(visible.chainIds()),
                        HotelService.nonEmpty(visible.hotelIds()))
                .forEach(a -> byUser.computeIfAbsent(a.getUser(), u -> new ArrayList<>()).add(a));
        return byUser.entrySet().stream().map(e -> AccountViews.profile(e.getKey(), e.getValue())).toList();
    }

    static RoleAssignment create(UserAccount user, Role role, ScopeResolver.Scope scope) {
        return switch (role) {
            case SUPER_ADMIN -> RoleAssignment.superAdmin(user);
            case CHAIN_ADMIN -> RoleAssignment.chainAdmin(user, scope.chain());
            case HOTEL_MANAGER -> RoleAssignment.hotelManager(user, scope.hotel());
            case RECEPTIONIST -> RoleAssignment.receptionist(user, scope.hotel());
            case CUSTOMER -> RoleAssignment.customer(user);
        };
    }

    private static Target targetOf(RoleAssignment a) {
        return switch (a.getRole().scope()) {
            case SYSTEM -> Target.system();
            case CHAIN -> Target.chain(a.getChain().getId());
            case HOTEL -> Target.hotel(a.getHotel().getChain().getId(), a.getHotel().getId());
        };
    }

    private static boolean sameAssignment(RoleAssignment a, Role role, ScopeResolver.Scope scope) {
        return a.getRole() == role
                && Objects.equals(a.getChain() == null ? null : a.getChain().getId(),
                        scope.chain() == null ? null : scope.chain().getId())
                && Objects.equals(a.getHotel() == null ? null : a.getHotel().getId(),
                        scope.hotel() == null ? null : scope.hotel().getId());
    }
}
