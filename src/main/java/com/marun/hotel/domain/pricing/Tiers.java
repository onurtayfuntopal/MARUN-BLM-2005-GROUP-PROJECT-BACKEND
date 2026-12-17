package com.marun.hotel.domain.pricing;

import java.math.BigDecimal;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

/** Eşik → çarpan. Değerin karşıladığı en yüksek eşik geçerlidir. */
public record Tiers(NavigableMap<Integer, BigDecimal> byThreshold) {

    public Tiers {
        byThreshold = new TreeMap<>(byThreshold);
    }

    public static Tiers of(Map<Integer, BigDecimal> byThreshold) {
        return new Tiers(new TreeMap<>(byThreshold));
    }

    public Optional<BigDecimal> forValue(long value) {
        Map.Entry<Integer, BigDecimal> entry = byThreshold.floorEntry((int) Math.min(value, Integer.MAX_VALUE));
        return Optional.ofNullable(entry).map(Map.Entry::getValue);
    }
}
