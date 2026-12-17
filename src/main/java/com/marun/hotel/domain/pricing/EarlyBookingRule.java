package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.util.Optional;

/** Girişe en az eşik kadar gün varken yapılan rezervasyon. */
public record EarlyBookingRule(Tiers tiers) implements StayPricingRule {

    @Override
    public PricingRuleType type() {
        return PricingRuleType.EARLY_BOOKING;
    }

    @Override
    public Optional<BigDecimal> multiplier(StayContext stay) {
        return tiers.forValue(stay.daysInAdvance());
    }
}
