package com.marun.hotel.domain.pricing;

import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationNight;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dinamik fiyat hesabı (docs/phases/05-business.md, "Hesaplama"):
 * <ol>
 *   <li>Her gece: taban fiyat × gecelik çarpanlar, kuruşa yuvarlanır (HALF_UP).</li>
 *   <li>Gecelerin toplamı ara toplamdır.</li>
 *   <li>Konaklama kuralları sırayla uygulanır; her adım kuruşa yuvarlanır.</li>
 * </ol>
 */
public final class PriceCalculator {

    private PriceCalculator() {
    }

    /**
     * @param occupancyPercent gece → doluluk yüzdesi; eksik gece 0 sayılır
     * @param bookingDate      rezervasyonun yapıldığı gün (Türkiye saatiyle)
     */
    public static PriceQuote calculate(BigDecimal basePrice, StayPeriod stay, LocalDate bookingDate,
                                       Map<LocalDate, Integer> occupancyPercent, long completedStays,
                                       PricingRuleSet rules) {
        List<ReservationNight> nights = new ArrayList<>();
        for (LocalDate date : stay.nightDates()) {
            NightContext night = new NightContext(date, occupancyPercent.getOrDefault(date, 0));
            BigDecimal season = product(rules, night, PricingRuleType.SEASON);
            BigDecimal occupancy = product(rules, night, PricingRuleType.OCCUPANCY);
            BigDecimal other = rules.nightly().stream()
                    .filter(r -> r.type() != PricingRuleType.SEASON && r.type() != PricingRuleType.OCCUPANCY)
                    .map(r -> r.multiplier(night))
                    .reduce(BigDecimal.ONE, BigDecimal::multiply);
            BigDecimal price = round(basePrice.multiply(season).multiply(occupancy).multiply(other));
            nights.add(new ReservationNight(date, basePrice, season, occupancy, price));
        }
        BigDecimal subtotal = Checks.money(nights.stream().map(ReservationNight::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        StayContext context = new StayContext(stay.nights(), ChronoUnit.DAYS.between(bookingDate, stay.checkIn()),
                completedStays);
        List<ReservationAdjustment> adjustments = new ArrayList<>();
        BigDecimal running = subtotal;
        for (StayPricingRule rule : rules.stay()) {
            Optional<BigDecimal> multiplier = rule.multiplier(context);
            if (multiplier.isPresent()) {
                BigDecimal next = round(running.multiply(multiplier.get()));
                adjustments.add(new ReservationAdjustment(rule.type(), multiplier.get(), next.subtract(running)));
                running = next;
            }
        }
        return new PriceQuote(nights, subtotal, adjustments, running);
    }

    private static BigDecimal product(PricingRuleSet rules, NightContext night, PricingRuleType type) {
        return rules.nightly().stream().filter(r -> r.type() == type)
                .map(r -> r.multiplier(night))
                .reduce(BigDecimal.ONE, BigDecimal::multiply);
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
