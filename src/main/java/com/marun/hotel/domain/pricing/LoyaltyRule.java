package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.util.Optional;

/** Aynı zincirde en az eşik kadar tamamlanmış konaklaması olan misafir. */
public record LoyaltyRule(Tiers tiers) implements StayPricingRule {

    @Override
    public PricingRuleType type() {
        return PricingRuleType.LOYALTY;
    }

    @Override
    public Optional<BigDecimal> multiplier(StayContext stay) {
        return tiers.forValue(stay.completedStays());
    }
}
