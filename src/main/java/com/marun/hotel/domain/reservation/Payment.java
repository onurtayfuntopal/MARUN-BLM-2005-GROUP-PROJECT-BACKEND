package com.marun.hotel.domain.reservation;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.CreatedEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;

/**
 * Simüle ödeme veya iade kaydı. Kart bilgisi bilerek tutulmaz.
 * Aynı {@code idempotencyKey} ikinci kez kullanılamaz; çift tıklama tek tahsilat üretir.
 */
@Entity
public class Payment extends CreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Reservation reservation;

    @Enumerated(EnumType.STRING)
    private PaymentType type;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private String providerRef;
    private String idempotencyKey;

    protected Payment() {
    }

    public Payment(Reservation reservation, PaymentType type, BigDecimal amount, PaymentStatus status,
                   String providerRef, String idempotencyKey) {
        this.reservation = Checks.required(reservation, "Rezervasyon boş olamaz");
        this.type = Checks.required(type, "Ödeme türü boş olamaz");
        this.amount = Checks.positiveMoney(amount, "Tutar");
        this.status = Checks.required(status, "Ödeme durumu boş olamaz");
        this.providerRef = Checks.optionalText(providerRef, 100, "Ödeme referansı");
        this.idempotencyKey = Checks.text(idempotencyKey, 100, "İşlem anahtarı");
    }

    public boolean isSucceeded() {
        return status == PaymentStatus.SUCCEEDED;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public PaymentType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getProviderRef() {
        return providerRef;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
