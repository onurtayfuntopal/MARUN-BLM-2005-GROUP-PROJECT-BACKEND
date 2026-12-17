package com.marun.hotel.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Doğrulanmış istek. Asıl yetki kontrolü servislerde {@link AccessPolicy} ile yapılır; buradaki roller yalnızca
 * bilgi amaçlıdır.
 */
public class CurrentUserAuthentication extends AbstractAuthenticationToken {

    private final CurrentUser user;

    public CurrentUserAuthentication(CurrentUser user) {
        super(user.grants().stream().map(g -> new SimpleGrantedAuthority("ROLE_" + g.role().name()))
                .distinct().toList());
        this.user = user;
        setAuthenticated(true);
    }

    @Override
    public CurrentUser getPrincipal() {
        return user;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public String getName() {
        return user.id().toString();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CurrentUserAuthentication o && o.user.equals(user);
    }

    @Override
    public int hashCode() {
        return user.hashCode();
    }
}
