package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.util.Optional;

/** En az eşik kadar gecelik konaklama. */
public record LongStayRule(Tiers tiers) implements StayPricingRule {

    @Override
    public PricingRuleType type() {
        return PricingRuleType.LONG_STAY;
    }

    @Override
    public Optional<BigDecimal> multiplier(StayContext stay) {
        return tiers.forValue(stay.nights());
    }
}
