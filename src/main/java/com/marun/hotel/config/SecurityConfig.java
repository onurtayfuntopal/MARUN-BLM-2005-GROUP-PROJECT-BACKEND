package com.marun.hotel.config;

import com.marun.hotel.security.JwtCurrentUserConverter;
import com.marun.hotel.web.Api;
import com.marun.hotel.web.ClientAddressResolver;
import com.marun.hotel.web.PasswordChangeFilter;
import com.marun.hotel.web.ProblemResponses;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Açıkça izin verilmeyen her adres giriş ister. JWT {@code Authorization: Bearer} başlığından okunur; sunucu
 * oturumu tutulmaz. Rol ve kapsam kontrolü servislerdedir ({@code AccessPolicy}); burada yalnızca "giriş yapılmış
 * mı" sorulur. API'yi yalnızca Next.js sunucusu çağırdığı için CORS kapalıdır.
 */
@Configuration
@EnableConfigurationProperties(ClientAddressResolver.Properties.class)
public class SecurityConfig {

    /** Giriş gerektirmeyen adresler (docs/phases/06-api.md). */
    private static final String[] PUBLIC_POST = {
            Api.V1 + "/auth/register",
            Api.V1 + "/auth/login",
            Api.V1 + "/auth/refresh",
            Api.V1 + "/auth/logout",
            Api.V1 + "/quotes"
    };
    private static final String[] PUBLIC_GET = {
            Api.V1 + "/cities",
            Api.V1 + "/hotels",
            Api.V1 + "/hotels/*",
            Api.V1 + "/availability",
            "/actuator/health",
            // Yalnızca dev profilinde etkin, diğerlerinde 404 döner.
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/swagger-ui.html",
            "/swagger-ui/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder,
                                            JwtCurrentUserConverter converter, ProblemResponses problems)
            throws Exception {
        return http
                // Oturum çerezi kullanılmadığı için CSRF koruması gerekmez.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        // Hata sayfası: asıl hatanın yerine 401 dönmesin.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.decoder(jwtDecoder).jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(problems.unauthenticated())
                        .accessDeniedHandler(problems.forbidden()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(problems.unauthenticated())
                        .accessDeniedHandler(problems.forbidden()))
                .addFilterAfter(new PasswordChangeFilter(problems), BearerTokenAuthenticationFilter.class)
                .build();
    }
}
