package com.marun.hotel.domain.pricing;

public enum PricingRuleType {
    /** Belirli aylardaki geceler. */
    SEASON(Target.NIGHT),
    /** O gece otel doluluğu en az eşik yüzdesi. */
    OCCUPANCY(Target.NIGHT),
    /** Girişe en az eşik kadar gün varken yapılan rezervasyon. */
    EARLY_BOOKING(Target.STAY),
    /** En az eşik kadar gece. */
    LONG_STAY(Target.STAY),
    /** Aynı zincirde en az eşik kadar tamamlanmış konaklama. */
    LOYALTY(Target.STAY);

    /** Çarpanın her geceye mi, gecelerin toplamına mı uygulandığı. */
    public enum Target {
        NIGHT,
        STAY
    }

    private final Target target;

    PricingRuleType(Target target) {
        this.target = target;
    }

    public Target target() {
        return target;
    }
}
