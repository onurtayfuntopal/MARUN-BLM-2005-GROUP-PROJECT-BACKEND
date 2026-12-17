package com.marun.hotel.domain.pricing;

/**
 * Fiyat kuralı (Strategy). Hesaplama ({@link PriceCalculator}) yalnızca bu arayüzleri bilir; yeni bir kural
 * eklemek hesaplama kodunu değiştirmez.
 */
public sealed interface PricingRule permits NightlyPricingRule, StayPricingRule {

    PricingRuleType type();
}
