package com.marun.hotel.web;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.reservation.PaymentScenario;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.PaymentService;
import com.marun.hotel.service.PaymentService.PaymentResult;
import com.marun.hotel.service.ReservationService;
import com.marun.hotel.service.ReservationService.NewReservation;
import com.marun.hotel.service.ReservationService.StayChange;
import com.marun.hotel.service.Views.CancellationResult;
import com.marun.hotel.service.Views.PaymentView;
import com.marun.hotel.service.Views.ReservationView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Rezervasyon, ödeme, iptal ve resepsiyon işlemleri. */
@RestController
@RequestMapping(Api.V1 + "/reservations")
@SecurityRequirement(name = "bearer")
@Tag(name = "Rezervasyon")
public class ReservationController {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    /**
     * @param guestId personel başkası adına yaparken misafir kaydı; müşteri boş bırakır
     * @param phone   müşterinin bu zincirde ilk rezervasyonuysa ve hesabında telefon yoksa
     */
    public record CreateReservationRequest(
            @NotNull UUID roomTypeId,
            @Schema(example = "2027-05-30") @NotNull LocalDate checkIn,
            @Schema(example = "2027-06-03") @NotNull LocalDate checkOut,
            @Schema(example = "2") @Min(1) int guests,
            UUID guestId,
            @Size(max = 30) String phone,
            @Schema(description = "Teklifte gösterilen toplam; farklıysa 409 PRICE_CHANGED", example = "3933.00")
            BigDecimal expectedTotal) {
    }

    /** Onaylı rezervasyonda fiyat artarsa fark bu senaryoyla tahsil edilir. */
    public record ChangeReservationRequest(
            UUID roomTypeId,
            @NotNull LocalDate checkIn,
            @NotNull LocalDate checkOut,
            @Min(1) int guests,
            BigDecimal expectedTotal,
            PaymentScenario scenario) {
    }

    public record PaymentRequest(@Schema(description = "Simülasyon sonucu", example = "SUCCESS")
                                 @NotNull PaymentScenario scenario) {
    }

    public record CancelRequest(@Size(max = 500) String reason) {
    }

    public record RoomChangeRequest(@NotNull UUID roomId) {
    }

    private final ReservationService reservations;
    private final PaymentService payments;

    public ReservationController(ReservationService reservations, PaymentService payments) {
        this.reservations = reservations;
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Rezervasyon oluşturma", description = """
            Oda 15 dakika ödeme için tutulur (holdExpiresAt). Boş oda kalmadıysa 409 NO_ROOM_AVAILABLE, fiyat \
            değiştiyse 409 PRICE_CHANGED.""")
    public ReservationView create(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                  @Valid @RequestBody CreateReservationRequest request) {
        return reservations.create(actor, new NewReservation(request.roomTypeId(), request.checkIn(),
                request.checkOut(), request.guests(), request.guestId(), request.phone(), request.expectedTotal()));
    }

    @GetMapping
    @Operation(summary = "Rezervasyon listesi", description = """
            hotelId verilmezse giriş yapanın kendi rezervasyonları. Personel hotelId ve tarih aralığıyla \
            (from dahil, to hariç) otelin rezervasyonlarını görür.""")
    public PageResponse<ReservationView> list(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                              @RequestParam(required = false) UUID hotelId,
                                              @RequestParam(required = false) LocalDate from,
                                              @RequestParam(required = false) LocalDate to,
                                              @ParameterObject Pageable page) {
        if (hotelId == null) {
            return PageResponse.of(reservations.mine(actor, page));
        }
        if (from == null || to == null) {
            throw DomainException.invalid("Otel listesi için from ve to tarihleri verilmeli");
        }
        return PageResponse.of(reservations.forHotel(actor, hotelId, from, to, page));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Rezervasyon detayı", description = "Kapsam dışı rezervasyon 404 döner.")
    public ReservationView get(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                               @PathVariable UUID id) {
        return reservations.get(actor, id);
    }

    @GetMapping("/by-code/{code}")
    @Operation(summary = "Rezervasyon koduyla arama")
    public ReservationView byCode(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                  @PathVariable String code) {
        return reservations.getByCode(actor, code);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Tarih, oda tipi veya kişi sayısı değişikliği", description = """
            Ödeme bekleyen rezervasyonda her zaman, onaylıda girişe 48 saat veya daha fazla varken. Fiyat yeniden \
            hesaplanır; onaylıda fark tahsil (Idempotency-Key ve scenario gerekir) veya iade edilir. Ödeme süresi \
            uzamaz.""")
    public ReservationView change(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                  @PathVariable UUID id,
                                  @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
                                  @Valid @RequestBody ChangeReservationRequest request) {
        return reservations.change(actor, id, new StayChange(request.roomTypeId(), request.checkIn(),
                request.checkOut(), request.guests(), request.expectedTotal(), request.scenario(), idempotencyKey));
    }

    @PostMapping("/{id}/payments")
    @Operation(summary = "Ödeme (simülasyon)", description = """
            Idempotency-Key başlığı zorunludur; aynı anahtarla tekrar gelen istek ilk sonucu döner. Reddedilen \
            ödeme 422 PAYMENT_DECLINED döner ve kaydedilir; rezervasyon beklemede kalır. Süresi dolmuşsa 409 \
            HOLD_EXPIRED.""")
    public PaymentResult pay(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                             @PathVariable UUID id,
                             @Parameter(required = true, example = "b5f0c8de-6c1e-4d6b-9a52-0f1f3c2a9e11")
                             @RequestHeader(IDEMPOTENCY_KEY) @NotBlank @Size(max = 100) String idempotencyKey,
                             @Valid @RequestBody PaymentRequest request) {
        return payments.pay(actor, id, request.scenario(), idempotencyKey);
    }

    @GetMapping("/{id}/payments")
    @Operation(summary = "Rezervasyonun ödeme ve iadeleri")
    public List<PaymentView> payments(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                      @PathVariable UUID id) {
        return payments.payments(actor, id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "İptal", description = """
            Ödeme bekleyen rezervasyon ücretsiz. Onaylıda girişe 48 saat veya daha fazla varsa tam iade, daha azsa \
            ilk gece kesilir.""")
    public CancellationResult cancel(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                     @PathVariable UUID id,
                                     @Valid @RequestBody(required = false) CancelRequest request) {
        return reservations.cancel(actor, id, request == null ? null : request.reason());
    }

    @PostMapping("/{id}/check-in")
    @Operation(summary = "Giriş (personel)")
    public ReservationView checkIn(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                   @PathVariable UUID id) {
        return reservations.checkIn(actor, id);
    }

    @PostMapping("/{id}/check-out")
    @Operation(summary = "Çıkış (personel)", description = "Gerçek çıkış zamanı kaydedilir; erken çıkışta iade yapılmaz.")
    public ReservationView checkOut(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                    @PathVariable UUID id) {
        return reservations.checkOut(actor, id);
    }

    @PostMapping("/{id}/no-show")
    @Operation(summary = "Gelmedi (personel)", description = "Giriş günü geçtikten sonra; ilk gece kesilir, kalanı iade edilir.")
    public CancellationResult noShow(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                     @PathVariable UUID id) {
        return reservations.markNoShow(actor, id);
    }

    @PostMapping("/{id}/room")
    @Operation(summary = "Oda değişikliği (personel)", description = "Aynı oteldeki başka bir oda; fiyat değişmez.")
    public ReservationView changeRoom(@Parameter(hidden = true) @AuthenticationPrincipal CurrentUser actor,
                                      @PathVariable UUID id, @Valid @RequestBody RoomChangeRequest request) {
        return reservations.changeRoom(actor, id, request.roomId());
    }
}
