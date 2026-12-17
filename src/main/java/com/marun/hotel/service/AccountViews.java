package com.marun.hotel.service;

import com.marun.hotel.domain.identity.AccountStatus;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Hesap ve rol sonuçları. Şifre hash'i ve hesap iç alanları dışarı çıkmaz. */
public final class AccountViews {

    private AccountViews() {
    }

    /** Bir rol ataması; kapsamı zincir veya otel olabilir. */
    public record RoleGrantView(UUID id, Role role, UUID chainId, String chainName, UUID hotelId, String hotelName) {
    }

    /** Hesap bilgisi ve rolleri. Kendi profilinde bütün roller, yönetim listesinde yalnızca kapsamdakiler görünür. */
    public record AccountProfile(UUID id, String email, String fullName, String phone, boolean active,
                                 boolean mustChangePassword, List<RoleGrantView> roles) {
    }

    static RoleGrantView role(RoleAssignment a) {
        return switch (a.getRole().scope()) {
            case SYSTEM -> new RoleGrantView(a.getId(), a.getRole(), null, null, null, null);
            case CHAIN -> new RoleGrantView(a.getId(), a.getRole(), a.getChain().getId(), a.getChain().getName(),
                    null, null);
            case HOTEL -> new RoleGrantView(a.getId(), a.getRole(), a.getHotel().getChain().getId(),
                    a.getHotel().getChain().getName(), a.getHotel().getId(), a.getHotel().getName());
        };
    }

    static AccountProfile profile(UserAccount user, List<RoleAssignment> roles) {
        return new AccountProfile(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                user.getStatus() == AccountStatus.ACTIVE, user.isMustChangePassword(),
                roles.stream().map(AccountViews::role)
                        .sorted(Comparator.comparing(RoleGrantView::role)).toList());
    }
}
