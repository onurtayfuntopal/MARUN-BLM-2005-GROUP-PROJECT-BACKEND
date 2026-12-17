package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;

/** O gece otel doluluğu eşiği karşılıyorsa çarpan. */
public record OccupancyRule(Tiers tiers) implements NightlyPricingRule {

    @Override
    public PricingRuleType type() {
        return PricingRuleType.OCCUPANCY;
    }

    @Override
    public BigDecimal multiplier(NightContext night) {
        return tiers.forValue(night.occupancyPercent()).orElse(BigDecimal.ONE);
    }
}
