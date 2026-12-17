package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Geçici şifreyle açılmış hesap, şifresini değiştirene kadar yalnızca {@code /me} ve {@code /auth} adreslerini
 * kullanabilir. Diğerleri {@code 403 PASSWORD_CHANGE_REQUIRED} alır.
 */
public class PasswordChangeFilter extends OncePerRequestFilter {

    private final ProblemResponses problems;

    public PasswordChangeFilter(ProblemResponses problems) {
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user && user.mustChangePassword()
                && !allowed(request.getRequestURI().substring(request.getContextPath().length()))) {
            problems.write(response, HttpStatus.FORBIDDEN, DomainException.PASSWORD_CHANGE_REQUIRED,
                    "Devam etmek için önce şifrenizi değiştirin");
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean allowed(String path) {
        return path.equals(Api.V1 + "/me") || path.startsWith(Api.V1 + "/me/") || path.startsWith(Api.V1 + "/auth/");
    }
}
