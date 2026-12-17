package com.marun.hotel.service;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.reservation.Payment;
import com.marun.hotel.domain.reservation.PaymentGateway;
import com.marun.hotel.domain.reservation.PaymentScenario;
import com.marun.hotel.domain.reservation.PaymentStatus;
import com.marun.hotel.domain.reservation.PaymentType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationStatus;
import com.marun.hotel.persistence.PaymentRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.service.Views.PaymentView;
import com.marun.hotel.service.Views.ReservationView;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ödeme ve iade. Ödeme ile süre dolumu aynı rezervasyon satırını kilitler; hangisi önce kilidi alırsa o geçerlidir.
 */
@Service
public class PaymentService {

    public record PaymentResult(PaymentView payment, ReservationView reservation) {
    }

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final Loader load;
    private final AccessPolicy policy;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, PaymentGateway gateway, Loader load, AccessPolicy policy,
                          Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.load = load;
        this.policy = policy;
        this.clock = clock;
    }

    /**
     * Ödeme bekleyen rezervasyonun tutarını tahsil eder ve rezervasyonu onaylar.
     * <ul>
     *   <li>Aynı anahtarla tekrar gelen istek ilk sonucu döner; ikinci kez para çekilmez.</li>
     *   <li>Reddedilen ödeme kaydedilir, rezervasyon beklemede kalır, {@code PAYMENT_DECLINED} döner.</li>
     *   <li>Süresi dolmuş rezervasyon iptal edilir, {@code HOLD_EXPIRED} döner.</li>
     * </ul>
     * Bu hatalarda yapılan kayıtlar geri alınmaz.
     */
    @Transactional(noRollbackFor = DomainException.class)
    public PaymentResult pay(CurrentUser actor, UUID reservationId, PaymentScenario scenario, String idempotencyKey) {
        String key = Checks.text(idempotencyKey, 100, "İşlem anahtarı");
        Checks.required(scenario, "Ödeme senaryosu boş olamaz");
        Reservation reservation = load.reservationForUpdate(reservationId);
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));

        var previous = payments.findByIdempotencyKey(key);
        if (previous.isPresent()) {
            Payment payment = previous.get();
            if (!payment.getReservation().equals(reservation) || payment.getType() != PaymentType.CHARGE) {
                throw DomainException.invalid("Bu işlem anahtarı başka bir işlemde kullanıldı");
            }
            return result(payment, reservation);
        }

        Instant now = clock.instant();
        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new DomainException(DomainException.INVALID_STATUS,
                    "Yalnızca ödeme bekleyen rezervasyon ödenebilir (mevcut durum: " + reservation.getStatus() + ")");
        }
        if (reservation.isHoldExpired(now)) {
            reservation.expireHold(now);
            throw new DomainException(DomainException.HOLD_EXPIRED, "Ödeme süresi doldu; rezervasyon iptal edildi");
        }
        Payment payment = charge(reservation, reservation.getTotalPrice(), scenario, key);
        if (payment.isSucceeded()) {
            reservation.confirm(actor.id(), now);
        }
        return result(payment, reservation);
    }

    @Transactional(readOnly = true)
    public List<PaymentView> payments(CurrentUser actor, UUID reservationId) {
        Reservation reservation = load.reservation(reservationId);
        policy.require(actor, Permission.RESERVATION_MANAGE, Loader.target(reservation));
        return payments.findByReservationIdOrderByCreatedAt(reservationId).stream().map(Views::payment).toList();
    }

    /** Başarılı tahsilatlar − iadeler. */
    BigDecimal netPaid(Reservation reservation) {
        return reservation.getId() == null ? Checks.money(BigDecimal.ZERO)
                : Checks.money(payments.netPaid(reservation.getId()));
    }

    /** Tahsilat yapar ve kaydeder; sonucu çağıran değerlendirir. */
    Payment charge(Reservation reservation, BigDecimal amount, PaymentScenario scenario, String idempotencyKey) {
        PaymentGateway.Result result = gateway.charge(amount, scenario, idempotencyKey);
        return payments.saveAndFlush(new Payment(reservation, PaymentType.CHARGE, amount,
                result.succeeded() ? PaymentStatus.SUCCEEDED : PaymentStatus.DECLINED, result.reference(),
                idempotencyKey));
    }

    /** Sıfırdan büyükse iade eder. */
    void refund(Reservation reservation, BigDecimal amount) {
        if (amount.signum() <= 0) {
            return;
        }
        String key = "refund-" + UUID.randomUUID();
        PaymentGateway.Result result = gateway.refund(amount, key);
        if (!result.succeeded()) {
            throw new IllegalStateException("İade yapılamadı: " + reservation.getCode());
        }
        payments.save(new Payment(reservation, PaymentType.REFUND, amount, PaymentStatus.SUCCEEDED,
                result.reference(), key));
    }

    private PaymentResult result(Payment payment, Reservation reservation) {
        if (payment.getStatus() == PaymentStatus.DECLINED) {
            throw new DomainException(DomainException.PAYMENT_DECLINED, "Ödeme reddedildi");
        }
        return new PaymentResult(Views.payment(payment), Views.reservation(reservation, netPaid(reservation)));
    }
}
