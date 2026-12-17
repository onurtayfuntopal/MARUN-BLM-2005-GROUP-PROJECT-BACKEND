package com.marun.hotel.security;

import com.marun.hotel.domain.identity.Role;
import java.util.List;
import java.util.UUID;

/**
 * İsteği yapan kullanıcı ve güncel rol atamaları. Her istekte veritabanından yüklenir ({@link CurrentUserLoader}).
 *
 * @param mustChangePassword geçici şifreli hesap; şifresini değiştirene kadar yalnızca kendi hesabıyla ilgili
 *                           işlemleri yapabilir (Faz 6)
 */
public record CurrentUser(UUID id, String email, boolean mustChangePassword, List<Grant> grants) {

    public CurrentUser {
        grants = List.copyOf(grants);
    }

    public boolean has(Role role) {
        return grants.stream().anyMatch(g -> g.role() == role);
    }

    public boolean isSuperAdmin() {
        return has(Role.SUPER_ADMIN);
    }
}
