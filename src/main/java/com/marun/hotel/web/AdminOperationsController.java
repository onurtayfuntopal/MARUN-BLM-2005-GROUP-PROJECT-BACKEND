package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.AccountService;
import com.marun.hotel.service.AccountViews.AccountProfile;
import com.marun.hotel.service.AccountViews.RoleGrantView;
import com.marun.hotel.service.GuestService;
import com.marun.hotel.service.PricingRuleService;
import com.marun.hotel.service.ReportService;
import com.marun.hotel.service.ReportService.OccupancyNight;
import com.marun.hotel.service.ReportService.RevenueLine;
import com.marun.hotel.service.ReservationService;
import com.marun.hotel.service.RoleAssignmentService;
import com.marun.hotel.service.StaffAccount;
import com.marun.hotel.service.Views.DailyList;
import com.marun.hotel.service.Views.GuestView;
import com.marun.hotel.service.Views.PricingRuleView;
import com.marun.hotel.service.Views.ReservationView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Fiyat kuralları, misafirler, personel hesapları ve raporlar. */
@RestController
@RequestMapping(Api.V1 + "/admin")
@SecurityRequirement(name = "bearer")
@Tag(name = "Yönetim: işletme", description = "Fiyat kuralları, misafirler, personel ve raporlar")
public class AdminOperationsController {

    /**
     * Sezon kuralında startMonth ve endMonth, diğerlerinde threshold gerekir. hotelId boşsa zincirin genel kuralı.
     */
    public record PricingRuleRequest(
            @NotNull UUID chainId,
            UUID hotelId,
            @Schema(example = "EARLY_BOOKING") @NotNull PricingRuleType type,
            @Schema(description = "Doluluk %, gün, gece veya konaklama sayısı", example = "30") Integer threshold,
            @Schema(example = "JUNE") Month startMonth,
            @Schema(example = "AUGUST") Month endMonth,
            @Schema(example = "0.90") @NotNull @DecimalMin("0.01") BigDecimal multiplier) {
    }

    public record PricingRuleUpdateRequest(@DecimalMin("0.01") BigDecimal multiplier, Boolean active) {
    }

    public record GuestRequest(
            @NotNull UUID chainId,
            @Schema(example = "Mehmet Demir") @NotBlank @Size(max = 150) String fullName,
            @Schema(example = "mehmet@example.com") @NotBlank @Email @Size(max = 254) String email,
            @Schema(example = "0555 111 22 33") @NotBlank @Size(max = 30) String phone) {
    }

    public record GuestUpdateRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 30) String phone) {
    }

    public record LinkAccountRequest(@Schema(description = "Müşterinin hesap e-postası", example = "musteri@marun.test")
                                     @NotBlank @Email String email) {
    }

    /** @param scopeId zincir rolünde zincir, otel rollerinde otel kimliği */
    public record StaffCreateRequest(
            @Schema(example = "yeni.resepsiyon@marun.test") @NotBlank @Email @Size(max = 254) String email,
            @Schema(example = "Zeynep Kaya") @NotBlank @Size(max = 150) String fullName,
            @Size(max = 30) String phone,
            @Schema(example = "RECEPTIONIST") @NotNull Role role,
            UUID scopeId) {
    }

    public record UserUpdateRequest(@NotNull Boolean active) {
    }

    public record RoleRequest(@Schema(example = "HOTEL_MANAGER") @NotNull Role role, UUID scopeId) {
    }

    private final PricingRuleService pricingRules;
    private final GuestService guests;
    private final ReservationService reservations;
    private final AccountService accounts;
    private final RoleAssignmentService roles;
    private final ReportService reports;

    public AdminOperationsController(PricingRuleService pricingRules, GuestService guests,
                                     ReservationService reservations, AccountService accounts,
                                     RoleAssignmentService roles, ReportService reports) {
        this.pricingRules = pricingRules;
        this.guests = guests;
        this.reservations = reservations;
        this.accounts = accounts;
        this.roles = roles;
        this.reports = reports;
    }

    // --- Fiyat kuralları ---

    @GetMapping("/pricing-rules")
    @Operation(summary = "Fiyat kuralları", description = """
            chainId: zincirin genel kuralları (zincir yöneticisi). hotelId: otelin kendi kuralları (otel müdürü). \
            Otelde bir türün kuralı varsa o tür için zincir kuralı uygulanmaz.""")
    public List<PricingRuleView> pricingRules(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                              @RequestParam(required = false) UUID chainId,
                                              @RequestParam(required = false) UUID hotelId) {
        if (hotelId != null) {
            return pricingRules.hotelRules(actor, hotelId);
        }
        if (chainId != null) {
            return pricingRules.chainRules(actor, chainId);
        }
        throw DomainException.invalid("chainId veya hotelId verilmeli");
    }

    @PostMapping("/pricing-rules")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Fiyat kuralı oluşturma", description = """
            Aynı kapsamda çakışan sezon veya aynı eşikte ikinci aktif kural 400 VALIDATION_FAILED döner.""")
    public PricingRuleView createPricingRule(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                             @Valid @RequestBody PricingRuleRequest r) {
        if (r.type() == PricingRuleType.SEASON) {
            if (r.startMonth() == null || r.endMonth() == null) {
                throw DomainException.invalid("Sezon kuralı için başlangıç ve bitiş ayı verilmeli");
            }
            return pricingRules.createSeason(actor, r.chainId(), r.hotelId(), r.startMonth(), r.endMonth(),
                    r.multiplier());
        }
        if (r.threshold() == null) {
            throw DomainException.invalid("Bu kural türü için eşik verilmeli");
        }
        return pricingRules.createThreshold(actor, r.chainId(), r.hotelId(), r.type(), r.threshold(),
                r.multiplier());
    }

    @PatchMapping("/pricing-rules/{id}")
    @Operation(summary = "Fiyat kuralı güncelleme", description = "Mevcut rezervasyonların fiyatı değişmez.")
    public PricingRuleView updatePricingRule(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                             @PathVariable UUID id, @Valid @RequestBody PricingRuleUpdateRequest r) {
        PricingRuleView result = null;
        if (r.multiplier() != null) {
            result = pricingRules.changeMultiplier(actor, id, r.multiplier());
        }
        if (r.active() != null) {
            result = pricingRules.setActive(actor, id, r.active());
        }
        if (result == null) {
            throw DomainException.invalid("Değiştirilecek bir alan verilmeli");
        }
        return result;
    }

    // --- Misafirler ---

    @GetMapping("/guests")
    @Operation(summary = "Misafir arama (e-postayla)", description = "Misafir kayıtları zincire aittir.")
    public List<GuestView> guests(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                  @RequestParam UUID chainId, @RequestParam @NotBlank String email) {
        return guests.searchByEmail(actor, chainId, email);
    }

    @PostMapping("/guests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Misafir kaydı (kapıdan gelen misafir)")
    public GuestView createGuest(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @Valid @RequestBody GuestRequest r) {
        return guests.create(actor, r.chainId(), r.fullName(), r.email(), r.phone());
    }

    @PatchMapping("/guests/{id}")
    @Operation(summary = "Misafir iletişim bilgileri")
    public GuestView updateGuest(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @PathVariable UUID id, @Valid @RequestBody GuestUpdateRequest r) {
        return guests.update(actor, id, r.fullName(), r.email(), r.phone());
    }

    @PostMapping("/guests/{id}/link-account")
    @Operation(summary = "Misafir kaydını müşteri hesabına bağlama", description = """
            Kimlik kontrolünden sonra personel yapar; e-posta eşleşmesiyle otomatik bağlama yapılmaz.""")
    public GuestView linkAccount(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                 @PathVariable UUID id, @Valid @RequestBody LinkAccountRequest r) {
        return guests.linkAccountByEmail(actor, id, r.email());
    }

    @GetMapping("/guests/{id}/reservations")
    @Operation(summary = "Misafirin rezervasyon geçmişi")
    public PageResponse<ReservationView> guestHistory(
            @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor, @PathVariable UUID id,
            @ParameterObject Pageable page) {
        return PageResponse.of(reservations.guestHistory(actor, id, page));
    }

    // --- Personel ---

    @GetMapping("/users")
    @Operation(summary = "Kapsamdaki personel", description = "Otel müdürü ve üstü. Yalnızca kapsamdaki roller görünür.")
    public List<AccountProfile> users(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor) {
        return roles.listStaff(actor);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Personel hesabı açma", description = """
            Hesap geçici şifreyle açılır; şifre yalnızca bu yanıtta görünür ve ilk girişte değiştirilmesi \
            zorunludur. Rolü verebilen hesabı da açabilir.""")
    public StaffAccount createUser(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                   @Valid @RequestBody StaffCreateRequest r) {
        return accounts.createStaff(actor, r.email(), r.fullName(), r.phone(), r.role(), r.scopeId());
    }

    @PatchMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Hesabı devre dışı bırakma veya açma (süper admin)", description = """
            Devre dışı hesabın oturumları hemen kapanır. Son aktif süper admin devre dışı bırakılamaz.""")
    public void updateUser(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                           @PathVariable UUID id, @Valid @RequestBody UserUpdateRequest r) {
        if (r.active()) {
            accounts.enable(actor, id);
        } else {
            accounts.disable(actor, id);
        }
    }

    @PostMapping("/users/{id}/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Rol verme", description = "Aynı rol zaten varsa mevcut atama döner.")
    public RoleGrantView grantRole(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                   @PathVariable UUID id, @Valid @RequestBody RoleRequest r) {
        return roles.assign(actor, id, r.role(), r.scopeId());
    }

    @DeleteMapping("/users/{id}/roles/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Rolü geri alma")
    public void revokeRole(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                           @PathVariable UUID id, @PathVariable UUID assignmentId) {
        roles.revoke(actor, id, assignmentId);
    }

    // --- Raporlar ---

    @GetMapping("/reports/occupancy")
    @Operation(summary = "Doluluk raporu", description = "Gece gece; hotelId veya chainId. from dahil, to hariç; en fazla 366 gün.")
    public List<OccupancyNight> occupancy(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                          @RequestParam(required = false) UUID hotelId,
                                          @RequestParam(required = false) UUID chainId,
                                          @Parameter(example = "2027-06-01") @RequestParam LocalDate from,
                                          @Parameter(example = "2027-07-01") @RequestParam LocalDate to) {
        if (hotelId != null) {
            return reports.hotelOccupancy(actor, hotelId, from, to);
        }
        if (chainId != null) {
            return reports.chainOccupancy(actor, chainId, from, to);
        }
        throw DomainException.invalid("hotelId veya chainId verilmeli");
    }

    @GetMapping("/reports/revenue")
    @Operation(summary = "Gelir raporu", description = "Otel ve ay bazında tahsilat − iade. Aylar YYYY-MM, iki uç dahil.")
    public List<RevenueLine> revenue(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                     @RequestParam(required = false) UUID hotelId,
                                     @RequestParam(required = false) UUID chainId,
                                     @Parameter(schema = @Schema(type = "string", example = "2027-01"))
                                     @RequestParam YearMonth from,
                                     @Parameter(schema = @Schema(type = "string", example = "2027-12"))
                                     @RequestParam YearMonth to) {
        if (hotelId != null) {
            return reports.hotelRevenue(actor, hotelId, from, to);
        }
        if (chainId != null) {
            return reports.chainRevenue(actor, chainId, from, to);
        }
        throw DomainException.invalid("hotelId veya chainId verilmeli");
    }

    @GetMapping("/reports/daily")
    @Operation(summary = "Günlük liste", description = "Gelecekler, ayrılacaklar ve oteldekiler. Tarih verilmezse bugün.")
    public DailyList daily(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                           @RequestParam UUID hotelId,
                           @RequestParam(required = false) LocalDate date) {
        return reports.dailyList(actor, hotelId, date);
    }
}
