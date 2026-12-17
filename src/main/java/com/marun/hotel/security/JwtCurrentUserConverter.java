package com.marun.hotel.security;

import com.marun.hotel.domain.common.DomainException;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/**
 * İmzası ve süresi doğrulanmış token'dan {@link CurrentUser} yükler. Token yalnızca kullanıcı kimliğini taşır;
 * roller her istekte veritabanından okunur. Hesap silinmiş veya devre dışıysa istek {@code 401} alır.
 */
@Component
public class JwtCurrentUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final CurrentUserLoader loader;

    public JwtCurrentUserConverter(CurrentUserLoader loader) {
        this.loader = loader;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Token geçersiz");
        }
        try {
            return new CurrentUserAuthentication(loader.load(userId));
        } catch (DomainException e) {
            throw new InvalidBearerTokenException("Oturum geçersiz");
        }
    }
}
