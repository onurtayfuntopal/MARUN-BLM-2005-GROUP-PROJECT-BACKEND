package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.util.Optional;

/** Gecelerin toplamına uygulanan kural: erken rezervasyon, uzun konaklama, sadakat. */
public non-sealed interface StayPricingRule extends PricingRule {

    Optional<BigDecimal> multiplier(StayContext stay);
}
