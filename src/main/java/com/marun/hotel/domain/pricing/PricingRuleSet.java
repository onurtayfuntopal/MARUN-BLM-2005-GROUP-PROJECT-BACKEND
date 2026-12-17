package com.marun.hotel.domain.pricing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Bir otelde geçerli kurallar. Kayıtlı tanımlardan oluşturulur:
 * <ul>
 *   <li>Otelde bir türün aktif kuralı varsa o tür için zincir kuralları kullanılmaz.</li>
 *   <li>Aynı türün birden fazla eşiği tek kuralda toplanır; karşılanan en yüksek eşik geçerlidir.</li>
 *   <li>Konaklama kuralları tür sırasıyla uygulanır: erken rezervasyon, uzun konaklama, sadakat.</li>
 * </ul>
 */
public record PricingRuleSet(List<NightlyPricingRule> nightly, List<StayPricingRule> stay) {

    public PricingRuleSet {
        nightly = List.copyOf(nightly);
        stay = stay.stream().sorted(Comparator.comparing(PricingRule::type)).toList();
    }

    public static PricingRuleSet from(List<PricingRuleDefinition> definitions) {
        Map<PricingRuleType, List<PricingRuleDefinition>> byType = definitions.stream()
                .filter(PricingRuleDefinition::isActive)
                .collect(Collectors.groupingBy(PricingRuleDefinition::getType,
                        () -> new EnumMap<>(PricingRuleType.class), Collectors.toList()));
        List<NightlyPricingRule> nightly = new ArrayList<>();
        List<StayPricingRule> stay = new ArrayList<>();
        byType.forEach((type, all) -> {
            List<PricingRuleDefinition> hotelLevel = all.stream().filter(d -> d.getHotel() != null).toList();
            List<PricingRuleDefinition> effective = hotelLevel.isEmpty() ? all : hotelLevel;
            switch (type) {
                case SEASON -> effective.forEach(d ->
                        nightly.add(new SeasonRule(d.getStartMonth(), d.getEndMonth(), d.getMultiplier())));
                case OCCUPANCY -> nightly.add(new OccupancyRule(tiers(effective)));
                case EARLY_BOOKING -> stay.add(new EarlyBookingRule(tiers(effective)));
                case LONG_STAY -> stay.add(new LongStayRule(tiers(effective)));
                case LOYALTY -> stay.add(new LoyaltyRule(tiers(effective)));
            }
        });
        return new PricingRuleSet(nightly, stay);
    }

    private static Tiers tiers(List<PricingRuleDefinition> definitions) {
        return Tiers.of(definitions.stream().collect(Collectors.toMap(PricingRuleDefinition::getThreshold,
                PricingRuleDefinition::getMultiplier, (a, b) -> a)));
    }
}
