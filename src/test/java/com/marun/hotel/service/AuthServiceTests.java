package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.identity.RefreshToken;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.persistence.RefreshTokenRepository;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.CurrentUserLoader;
import com.marun.hotel.security.Grant;
import com.marun.hotel.security.LoginAttemptLimiter;
import com.marun.hotel.security.TokenService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AuthServiceTests {

    private static final String PASSWORD = "Gizli.Sifre-2027";
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), "admin@test.example", false,
            List.of(Grant.superAdmin()));

    @Autowired private AuthService auth;
    @Autowired private AccountService accounts;
    @Autowired private TokenService tokens;
    @Autowired private CurrentUserLoader loader;
    @Autowired private RefreshTokenRepository refreshTokens;
    @Autowired private RoleAssignmentRepository roles;
    @Autowired private HotelChainRepository chains;

    /** Deneme sınırı bellekte tutulur; testler birbirini etkilemesin diye her test kendi istemci anahtarını kullanır. */
    private final String client = "client-" + UUID.randomUUID();

    @Test
    void registeredCustomerLogsInAndIsRecognizedByToken() {
        UserAccount user = accounts.registerCustomer("Ayse@Example.com", PASSWORD, "Ayşe Yılmaz", "555 000 00 00");

        AuthTokens session = auth.login("ayse@EXAMPLE.com", PASSWORD, client);
        CurrentUser current = loader.load(tokens.verifyAccessToken(session.accessToken()));

        assertThat(current.id()).isEqualTo(user.getId());
        assertThat(current.grants()).containsExactly(Grant.customer());
        assertThat(session.mustChangePassword()).isFalse();
        assertThat(refreshTokens.findByTokenHash(session.refreshToken())).as("düz değer saklanmaz").isEmpty();
        assertThat(refreshTokens.findByTokenHash(tokens.hashRefreshToken(session.refreshToken()))).isPresent();
    }

    @Test
    void registrationRejectsDuplicateEmailAndWeakPassword() {
        accounts.registerCustomer("ali@example.com", PASSWORD, "Ali Veli", null);

        assertThatThrownBy(() -> accounts.registerCustomer("ALI@example.com", PASSWORD, "Ali İki", null))
                .hasFieldOrPropertyWithValue("code", DomainException.EMAIL_TAKEN);
        assertThatThrownBy(() -> accounts.registerCustomer("veli@example.com", "1234567", "Veli", null))
                .hasFieldOrPropertyWithValue("code", DomainException.VALIDATION_FAILED);
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);

        Throwable wrongPassword = catchLogin("ayse@example.com", "yanlis-sifre");
        Throwable unknownEmail = catchLogin("kimse@example.com", PASSWORD);

        assertThat(wrongPassword).hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
        assertThat(unknownEmail).hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED)
                .hasMessage(wrongPassword.getMessage());
    }

    @Test
    void blocksLoginAfterFiveFailuresEvenWithCorrectPassword() {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            catchLogin("ayse@example.com", "yanlis-" + i);
        }

        assertThatThrownBy(() -> auth.login("ayse@example.com", PASSWORD, client))
                .hasFieldOrPropertyWithValue("code", DomainException.TOO_MANY_ATTEMPTS);
        assertThat(auth.login("ayse@example.com", PASSWORD, client + "-baska")).isNotNull();
    }

    @Test
    void refreshRotatesTheToken() {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        AuthTokens first = auth.login("ayse@example.com", PASSWORD, client);

        AuthTokens second = auth.refresh(first.refreshToken());

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(refreshTokens.findByTokenHash(tokens.hashRefreshToken(first.refreshToken())))
                .get().extracting(RefreshToken::isRevoked).isEqualTo(true);
        assertThat(auth.refresh(second.refreshToken())).isNotNull();
    }

    /** Çalınmış token senaryosu: eski token tekrar gelirse kullanıcının bütün oturumları kapanır. */
    @Test
    void reusedRefreshTokenClosesEverySession() {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        AuthTokens phone = auth.login("ayse@example.com", PASSWORD, client);
        AuthTokens laptop = auth.login("ayse@example.com", PASSWORD, client);
        AuthTokens rotated = auth.refresh(phone.refreshToken());

        assertThatThrownBy(() -> auth.refresh(phone.refreshToken()))
                .hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
        assertThatThrownBy(() -> auth.refresh(rotated.refreshToken())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> auth.refresh(laptop.refreshToken())).isInstanceOf(DomainException.class);
    }

    @Test
    void expiredOrUnknownRefreshTokenIsRejected() {
        UserAccount user = accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        String raw = tokens.newRefreshToken();
        refreshTokens.save(new RefreshToken(user, tokens.hashRefreshToken(raw), Instant.now().minusSeconds(1)));

        assertThatThrownBy(() -> auth.refresh(raw)).hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
        assertThatThrownBy(() -> auth.refresh("uydurma")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> auth.refresh(null)).isInstanceOf(DomainException.class);
    }

    @Test
    void logoutClosesOnlyThatSession() {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        AuthTokens phone = auth.login("ayse@example.com", PASSWORD, client);
        AuthTokens laptop = auth.login("ayse@example.com", PASSWORD, client);

        auth.logout(phone.refreshToken());
        auth.logout("bilinmeyen");

        AuthTokens laptopRenewed = auth.refresh(laptop.refreshToken());
        assertThat(laptopRenewed).isNotNull();
        // Kapatılmış token'ın tekrar gelmesi de çalınma sayılır: bütün oturumlar kapanır.
        assertThatThrownBy(() -> auth.refresh(phone.refreshToken())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> auth.refresh(laptopRenewed.refreshToken())).isInstanceOf(DomainException.class);
    }

    @Test
    void passwordChangeClosesSessionsAndOldPasswordStopsWorking() {
        UserAccount user = accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        AuthTokens session = auth.login("ayse@example.com", PASSWORD, client);

        assertThatThrownBy(() -> accounts.changePassword(user.getId(), "yanlis-sifre", "Yeni.Sifre-2027"))
                .hasFieldOrPropertyWithValue("code", DomainException.VALIDATION_FAILED);
        accounts.changePassword(user.getId(), PASSWORD, "Yeni.Sifre-2027");

        assertThatThrownBy(() -> auth.refresh(session.refreshToken())).isInstanceOf(DomainException.class);
        assertThat(catchLogin("ayse@example.com", PASSWORD)).isInstanceOf(DomainException.class);
        assertThat(auth.login("ayse@example.com", "Yeni.Sifre-2027", client)).isNotNull();
    }

    @Test
    void staffAccountStartsWithTemporaryPasswordThatMustBeChanged() {
        HotelChain chain = chains.save(new HotelChain("Test Zinciri"));
        StaffAccount staff = accounts.createStaff(ADMIN, "yonetici@example.com", "Zincir Yöneticisi", null,
                Role.CHAIN_ADMIN, chain.getId());

        AuthTokens session = auth.login("yonetici@example.com", staff.temporaryPassword(), client);

        assertThat(staff.temporaryPassword()).hasSize(12);
        assertThat(staff.toString()).doesNotContain(staff.temporaryPassword());
        assertThat(session.mustChangePassword()).isTrue();
        assertThat(roles.findByUserId(staff.userId())).extracting(RoleAssignment::getRole)
                .containsExactly(Role.CHAIN_ADMIN);
        accounts.changePassword(staff.userId(), staff.temporaryPassword(), "Kalici.Sifre-2027");
        assertThat(auth.login("yonetici@example.com", "Kalici.Sifre-2027", client).mustChangePassword()).isFalse();
    }

    @Test
    void disabledAccountCannotLogInRefreshOrUseItsToken() {
        UserAccount user = accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        AuthTokens session = auth.login("ayse@example.com", PASSWORD, client);
        UUID userId = tokens.verifyAccessToken(session.accessToken());

        accounts.disable(ADMIN, user.getId());

        assertThat(catchLogin("ayse@example.com", PASSWORD))
                .hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
        assertThatThrownBy(() -> auth.refresh(session.refreshToken())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> loader.load(userId)).as("token süresi dolmasa da")
                .hasFieldOrPropertyWithValue("code", DomainException.UNAUTHENTICATED);
    }

    @Test
    void passwordsAndTokensDoNotAppearInLogs(CapturedOutput output) {
        accounts.registerCustomer("ayse@example.com", PASSWORD, "Ayşe Yılmaz", null);
        catchLogin("ayse@example.com", "Yanlis.Sifre-123");
        AuthTokens session = auth.login("ayse@example.com", PASSWORD, client);
        AuthTokens rotated = auth.refresh(session.refreshToken());
        try {
            auth.refresh(session.refreshToken());
        } catch (DomainException expected) {
            // tekrar kullanım: loglanır
        }

        assertThat(output.getAll())
                .contains("İptal edilmiş refresh token tekrar kullanıldı")
                .doesNotContain(PASSWORD, "Yanlis.Sifre-123", session.accessToken(), session.refreshToken(),
                        rotated.refreshToken());
        assertThat(session.toString()).doesNotContain(session.accessToken(), session.refreshToken());
    }

    private Throwable catchLogin(String email, String password) {
        try {
            auth.login(email, password, client);
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }
}
