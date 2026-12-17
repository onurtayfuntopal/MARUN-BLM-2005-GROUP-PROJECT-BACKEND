package com.marun.hotel.security;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Token'daki kullanıcı kimliğinden {@link CurrentUser} oluşturur. Roller her istekte yeniden okunur; geri alınan
 * rol veya devre dışı bırakılan hesap, token'ın süresi dolmadan etkisini kaybeder.
 */
@Component
public class CurrentUserLoader {

    private final UserAccountRepository users;
    private final RoleAssignmentRepository roles;

    public CurrentUserLoader(UserAccountRepository users, RoleAssignmentRepository roles) {
        this.users = users;
        this.roles = roles;
    }

    @Transactional(readOnly = true)
    public CurrentUser load(UUID userId) {
        UserAccount user = users.findById(userId)
                .filter(UserAccount::isActive)
                .orElseThrow(() -> new DomainException(DomainException.UNAUTHENTICATED, "Oturum geçersiz"));
        List<Grant> grants = roles.findWithScopeByUserId(userId).stream().map(CurrentUserLoader::toGrant).toList();
        return new CurrentUser(user.getId(), user.getEmail(), user.isMustChangePassword(), grants);
    }

    static Grant toGrant(RoleAssignment assignment) {
        return switch (assignment.getRole()) {
            case SUPER_ADMIN -> Grant.superAdmin();
            case CUSTOMER -> Grant.customer();
            case CHAIN_ADMIN -> Grant.chainAdmin(assignment.getChain().getId());
            case HOTEL_MANAGER -> Grant.hotelManager(assignment.getHotel().getChain().getId(),
                    assignment.getHotel().getId());
            case RECEPTIONIST -> Grant.receptionist(assignment.getHotel().getChain().getId(),
                    assignment.getHotel().getId());
        };
    }
}
