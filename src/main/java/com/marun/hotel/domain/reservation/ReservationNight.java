package com.marun.hotel.domain.reservation;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Bir gecenin dondurulmuş fiyatı. Kural sonradan değişse de bu satır değişmez. */
@Embeddable
public record ReservationNight(
        LocalDate nightDate,
        BigDecimal basePrice,
        BigDecimal seasonMultiplier,
        BigDecimal occupancyMultiplier,
        BigDecimal price) {

    public ReservationNight {
        Checks.required(nightDate, "Gece boş olamaz");
        basePrice = Checks.positiveMoney(basePrice, "Taban fiyat");
        seasonMultiplier = multiplier(seasonMultiplier);
        occupancyMultiplier = multiplier(occupancyMultiplier);
        price = Checks.money(Checks.required(price, "Fiyat boş olamaz"));
        if (price.signum() < 0) {
            throw DomainException.invalid("Gece fiyatı negatif olamaz");
        }
    }

    private static BigDecimal multiplier(BigDecimal value) {
        Checks.required(value, "Çarpan boş olamaz");
        if (value.signum() <= 0) {
            throw DomainException.invalid("Çarpan pozitif olmalı");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }
}
