package com.marun.hotel.domain.reservation;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.pricing.PricingRuleType;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Gecelerin toplamına uygulanan kural. {@code amount} toplama etkisidir, indirimde negatiftir. */
@Embeddable
public record ReservationAdjustment(
        @Enumerated(EnumType.STRING) PricingRuleType ruleType,
        BigDecimal multiplier,
        BigDecimal amount) {

    public ReservationAdjustment {
        Checks.required(ruleType, "Kural türü boş olamaz");
        if (ruleType.target() != PricingRuleType.Target.STAY) {
            throw DomainException.invalid(ruleType + " gecelik bir kuraldır, toplama uygulanmaz");
        }
        Checks.required(multiplier, "Çarpan boş olamaz");
        if (multiplier.signum() <= 0) {
            throw DomainException.invalid("Çarpan pozitif olmalı");
        }
        multiplier = multiplier.setScale(4, RoundingMode.HALF_UP);
        amount = Checks.money(Checks.required(amount, "Tutar boş olamaz"));
    }
}
