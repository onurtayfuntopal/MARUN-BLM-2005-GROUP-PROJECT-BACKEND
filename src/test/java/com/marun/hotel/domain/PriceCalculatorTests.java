package com.marun.hotel.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.pricing.PriceCalculator;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import com.marun.hotel.domain.pricing.PricingRuleSet;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationNight;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** docs/phases/05-business.md, "Hesaplama" ve "Varsayılan kurallar". */
class PriceCalculatorTests {

    private static final BigDecimal BASE = new BigDecimal("1000");
    private static final LocalDate MAY_30 = LocalDate.of(2027, 5, 30);

    private final DomainFixtures f = new DomainFixtures();

    /** Zincire kopyalanan varsayılan kurallar. */
    private List<PricingRuleDefinition> defaults() {
        return new ArrayList<>(List.of(
                PricingRuleDefinition.season(f.chain, null, Month.JUNE, Month.AUGUST, new BigDecimal("1.30")),
                PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.OCCUPANCY, 80, new BigDecimal("1.25")),
                PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.EARLY_BOOKING, 30,
                        new BigDecimal("0.90")),
                PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.LONG_STAY, 7, new BigDecimal("0.92")),
                PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.LOYALTY, 3, new BigDecimal("0.95"))));
    }

    private PriceQuote quote(StayPeriod stay, LocalDate bookedOn, Map<LocalDate, Integer> occupancy, long stays,
                             List<PricingRuleDefinition> rules) {
        return PriceCalculator.calculate(BASE, stay, bookedOn, occupancy, stays, PricingRuleSet.from(rules));
    }

    @Test
    void documentedExampleCosts3933() {
        // 1000 TL, 30 Mayıs–3 Haziran (4 gece), 45 gün önce, sadık misafir.
        StayPeriod stay = new StayPeriod(MAY_30, LocalDate.of(2027, 6, 3));

        PriceQuote quote = quote(stay, MAY_30.minusDays(45), Map.of(), 3, defaults());

        assertThat(quote.nights()).extracting(ReservationNight::price)
                .containsExactly(money("1000.00"), money("1000.00"), money("1300.00"), money("1300.00"));
        assertThat(quote.subtotal()).isEqualByComparingTo("4600.00");
        assertThat(quote.adjustments()).extracting(ReservationAdjustment::ruleType)
                .containsExactly(PricingRuleType.EARLY_BOOKING, PricingRuleType.LOYALTY);
        assertThat(quote.adjustments()).extracting(ReservationAdjustment::amount)
                .containsExactly(money("-460.00"), money("-207.00"));
        assertThat(quote.total()).isEqualByComparingTo("3933.00");
    }

    @Test
    void noRuleAppliesOffSeasonForAShortLastMinuteStay() {
        StayPeriod stay = new StayPeriod(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 3));

        PriceQuote quote = quote(stay, LocalDate.of(2027, 2, 28), Map.of(), 0, defaults());

        assertThat(quote.subtotal()).isEqualByComparingTo("2000.00");
        assertThat(quote.adjustments()).isEmpty();
        assertThat(quote.total()).isEqualByComparingTo("2000.00");
    }

    @ParameterizedTest(name = "doluluk %{0} → {1}")
    @CsvSource({"79, 1000.00", "80, 1250.00", "100, 1250.00"})
    void occupancyThresholdIsInclusive(int percent, String expected) {
        LocalDate night = LocalDate.of(2027, 3, 1);

        PriceQuote quote = quote(new StayPeriod(night, night.plusDays(1)), night, Map.of(night, percent), 0,
                defaults());

        assertThat(quote.total()).isEqualByComparingTo(expected);
        assertThat(quote.nights().getFirst().occupancyMultiplier())
                .isEqualByComparingTo(percent >= 80 ? "1.25" : "1");
    }

    @ParameterizedTest(name = "{0} gün önce → {1}")
    @CsvSource({"29, 1000.00", "30, 900.00"})
    void earlyBookingThresholdIsInclusive(int daysBefore, String expected) {
        LocalDate night = LocalDate.of(2027, 3, 1);

        PriceQuote quote = quote(new StayPeriod(night, night.plusDays(1)), night.minusDays(daysBefore), Map.of(), 0,
                defaults());

        assertThat(quote.total()).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0} gece → {1}")
    @CsvSource({"6, 6000.00", "7, 6440.00"})
    void longStayThresholdIsInclusive(int nights, String expected) {
        LocalDate checkIn = LocalDate.of(2027, 3, 1);

        PriceQuote quote = quote(new StayPeriod(checkIn, checkIn.plusDays(nights)), checkIn, Map.of(), 0, defaults());

        assertThat(quote.total()).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0} konaklama → {1}")
    @CsvSource({"2, 1000.00", "3, 950.00", "10, 950.00"})
    void loyaltyThresholdIsInclusive(long stays, String expected) {
        LocalDate night = LocalDate.of(2027, 3, 1);

        PriceQuote quote = quote(new StayPeriod(night, night.plusDays(1)), night, Map.of(), stays, defaults());

        assertThat(quote.total()).isEqualByComparingTo(expected);
    }

    @Test
    void highestMatchingThresholdWins() {
        List<PricingRuleDefinition> rules = defaults();
        rules.add(PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.EARLY_BOOKING, 90,
                new BigDecimal("0.80")));
        LocalDate night = LocalDate.of(2027, 3, 1);
        StayPeriod stay = new StayPeriod(night, night.plusDays(1));

        assertThat(quote(stay, night.minusDays(60), Map.of(), 0, rules).total()).isEqualByComparingTo("900.00");
        assertThat(quote(stay, night.minusDays(90), Map.of(), 0, rules).total()).isEqualByComparingTo("800.00");
    }

    @Test
    void hotelRuleOverridesChainRulesOfTheSameTypeOnly() {
        Hotel hotel = f.hotel;
        List<PricingRuleDefinition> rules = defaults();
        rules.add(PricingRuleDefinition.season(f.chain, hotel, Month.JULY, Month.JULY, new BigDecimal("1.50")));
        StayPeriod june = new StayPeriod(LocalDate.of(2027, 6, 10), LocalDate.of(2027, 6, 11));
        StayPeriod july = new StayPeriod(LocalDate.of(2027, 7, 10), LocalDate.of(2027, 7, 11));

        // Otelin sezonu zincirin Haziran–Ağustos sezonunun yerini alır.
        assertThat(quote(june, june.checkIn(), Map.of(), 0, rules).total()).isEqualByComparingTo("1000.00");
        assertThat(quote(july, july.checkIn(), Map.of(), 0, rules).total()).isEqualByComparingTo("1500.00");
        // Diğer türlerde zincir kuralı geçerli kalır.
        assertThat(quote(july, july.checkIn(), Map.of(), 3, rules).total()).isEqualByComparingTo("1425.00");
    }

    @Test
    void inactiveRulesAreIgnored() {
        List<PricingRuleDefinition> rules = defaults();
        rules.getFirst().deactivate();
        StayPeriod june = new StayPeriod(LocalDate.of(2027, 6, 10), LocalDate.of(2027, 6, 11));

        assertThat(quote(june, june.checkIn(), Map.of(), 0, rules).total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void seasonMayWrapAroundTheYearEnd() {
        List<PricingRuleDefinition> rules = List.of(
                PricingRuleDefinition.season(f.chain, null, Month.DECEMBER, Month.FEBRUARY, new BigDecimal("1.10")));
        LocalDate dec31 = LocalDate.of(2027, 12, 31);

        PriceQuote quote = quote(new StayPeriod(dec31, dec31.plusDays(1)), dec31, Map.of(), 0, rules);

        assertThat(quote.total()).isEqualByComparingTo("1100.00");
        assertThat(quote(new StayPeriod(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 2)),
                LocalDate.of(2027, 3, 1), Map.of(), 0, rules).total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void eachStepRoundsHalfUpToCents() {
        // 333.33 × 1.25 = 416.6625 → 416.66; 416.66 × 0.95 = 395.827 → 395.83
        LocalDate night = LocalDate.of(2027, 3, 1);
        Map<LocalDate, Integer> occupancy = new HashMap<>();
        occupancy.put(night, 90);

        PriceQuote quote = PriceCalculator.calculate(new BigDecimal("333.33"), new StayPeriod(night, night.plusDays(1)),
                night, occupancy, 3, PricingRuleSet.from(defaults()));

        assertThat(quote.nights().getFirst().price()).isEqualByComparingTo("416.66");
        assertThat(quote.total()).isEqualByComparingTo("395.83");
    }

    @Test
    void firstNightChargeCarriesTheDiscountShare() {
        StayPeriod stay = new StayPeriod(MAY_30, LocalDate.of(2027, 6, 3));
        PriceQuote quote = quote(stay, MAY_30.minusDays(45), Map.of(), 3, defaults());
        var reservation = new com.marun.hotel.domain.reservation.Reservation("T1", f.standard, f.room101, f.guest,
                stay, 1, DomainFixtures.NOW.plusSeconds(900), DomainFixtures.STAFF, DomainFixtures.NOW);

        reservation.applyPricing(quote.nights(), quote.adjustments());

        // 1000 × 3933 / 4600 = 855.0
        assertThat(reservation.firstNightCharge()).isEqualByComparingTo("855.00");
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
