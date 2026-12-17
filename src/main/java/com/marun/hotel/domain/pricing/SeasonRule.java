package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.time.Month;

/** Belirli aylardaki gecelere çarpan. Başlangıç ayı bitişten sonraysa yıl sonunu aşar (Aralık–Şubat). */
public record SeasonRule(Month start, Month end, BigDecimal multiplier) implements NightlyPricingRule {

    @Override
    public PricingRuleType type() {
        return PricingRuleType.SEASON;
    }

    @Override
    public BigDecimal multiplier(NightContext night) {
        return includes(night.night().getMonth()) ? multiplier : BigDecimal.ONE;
    }

    public boolean includes(Month month) {
        int m = month.getValue();
        int s = start.getValue();
        int e = end.getValue();
        return s <= e ? m >= s && m <= e : m >= s || m <= e;
    }
}
