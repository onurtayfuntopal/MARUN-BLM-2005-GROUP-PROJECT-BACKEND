package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;

/** Her geceye ayrı uygulanan kural: sezon, doluluk. */
public non-sealed interface NightlyPricingRule extends PricingRule {

    /** Kural o gece geçerli değilse 1 döner. */
    BigDecimal multiplier(NightContext night);
}
