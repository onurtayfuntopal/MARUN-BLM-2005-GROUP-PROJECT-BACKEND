package com.marun.hotel.web;

import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.AccountService;
import com.marun.hotel.service.AccountViews.AccountProfile;
import com.marun.hotel.service.AuthService;
import com.marun.hotel.service.AuthTokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Kayıt, giriş, token yenileme ve kullanıcının kendi hesabı. */
@RestController
@RequestMapping(Api.V1)
@Tag(name = "Kimlik", description = "Kayıt, giriş ve hesap")
public class AuthController {

    public record RegisterRequest(
            @Schema(example = "ayse@example.com") @NotBlank @Email @Size(max = 254) String email,
            @Schema(example = "Gizli.2026") @NotBlank @Size(min = 8, max = 72) String password,
            @Schema(example = "Ayşe Yılmaz") @NotBlank @Size(max = 150) String fullName,
            @Schema(example = "0555 000 00 00") @Size(max = 30) String phone) {
    }

    public record LoginRequest(
            @Schema(example = "musteri@marun.test") @NotBlank String email,
            @Schema(example = "Hotel.2026") @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ProfileUpdateRequest(
            @Schema(example = "Ayşe Yılmaz") @NotBlank @Size(max = 150) String fullName,
            @Schema(example = "0555 000 00 00") @Size(max = 30) String phone) {
    }

    public record PasswordChangeRequest(
            @NotBlank String currentPassword,
            @Schema(example = "Yeni.Sifre.2026") @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    private final AuthService auth;
    private final AccountService accounts;
    private final ClientAddressResolver clients;

    public AuthController(AuthService auth, AccountService accounts, ClientAddressResolver clients) {
        this.auth = auth;
        this.accounts = accounts;
        this.clients = clients;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Müşteri kaydı", description = "Her zaman yalnızca CUSTOMER rolü verilir. Ardından giriş yapılır.")
    public AccountProfile register(@Valid @RequestBody RegisterRequest request) {
        var user = accounts.registerCustomer(request.email(), request.password(), request.fullName(),
                request.phone());
        return accounts.profile(user.getId());
    }

    @PostMapping("/auth/login")
    @Operation(summary = "Giriş", description = """
            Access token (15 dk) ve refresh token (7 gün) döner. Aynı istemciden 15 dakikada 5 hatalı denemeden \
            sonra 429 TOO_MANY_ATTEMPTS. mustChangePassword true ise önce şifre değiştirilmelidir.""")
    public AuthTokens login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return auth.login(request.email(), request.password(), clients.resolve(http));
    }

    @PostMapping("/auth/refresh")
    @Operation(summary = "Token yenileme", description = """
            Refresh token her kullanımda yenilenir; eskisi geçersiz olur. Geçersiz kılınmış bir token tekrar \
            kullanılırsa kullanıcının bütün oturumları kapanır.""")
    public AuthTokens refresh(@Valid @RequestBody RefreshRequest request) {
        return auth.refresh(request.refreshToken());
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Çıkış", description = "Refresh token geçersiz kılınır.")
    public void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Kendi hesabım ve rollerim")
    public AccountProfile me(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor) {
        return accounts.profile(actor.id());
    }

    @PatchMapping("/me")
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Profil güncelleme")
    public AccountProfile updateMe(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                   @Valid @RequestBody ProfileUpdateRequest request) {
        accounts.updateProfile(actor.id(), request.fullName(), request.phone());
        return accounts.profile(actor.id());
    }

    @PostMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearer")
    @Operation(summary = "Şifre değiştirme", description = "Açık oturumların hepsi kapanır; yeniden giriş yapılır.")
    public void changePassword(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                               @Valid @RequestBody PasswordChangeRequest request) {
        accounts.changePassword(actor.id(), request.currentPassword(), request.newPassword());
    }
}
