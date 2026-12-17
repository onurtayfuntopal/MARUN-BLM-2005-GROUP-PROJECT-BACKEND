package com.marun.hotel.service;

import com.marun.hotel.domain.common.BusinessTime;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.pricing.PriceCalculator;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.domain.pricing.PricingRuleSet;
import com.marun.hotel.persistence.NightlyOccupancy;
import com.marun.hotel.persistence.OccupancyQueries;
import com.marun.hotel.persistence.PricingRuleDefinitionRepository;
import com.marun.hotel.persistence.ReservationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kuralları, doluluğu ve misafirin sadakatini toplayıp {@link PriceCalculator}'a verir. */
@Service
@Transactional(readOnly = true)
public class PricingService {

    private final PricingRuleDefinitionRepository rules;
    private final OccupancyQueries occupancy;
    private final ReservationRepository reservations;
    private final Clock clock;

    public PricingService(PricingRuleDefinitionRepository rules, OccupancyQueries occupancy,
                          ReservationRepository reservations, Clock clock) {
        this.rules = rules;
        this.occupancy = occupancy;
        this.reservations = reservations;
        this.clock = clock;
    }

    /**
     * @param guest                 sadakat için; misafir kaydı yoksa boş
     * @param excludedReservationId doluluğa katılmayacak rezervasyon (değiştirilen rezervasyonun kendisi); yoksa boş
     */
    public PriceQuote quote(RoomType roomType, StayPeriod stay, Guest guest, UUID excludedReservationId) {
        Hotel hotel = roomType.getHotel();
        PricingRuleSet ruleSet = PricingRuleSet.from(rules.findActiveForHotel(hotel.getChain().getId(), hotel.getId()));
        Map<LocalDate, Integer> occupancyByNight = occupancy
                .forHotelExcluding(hotel.getId(), stay, clock.instant(), excludedReservationId).stream()
                .collect(Collectors.toMap(NightlyOccupancy::night, NightlyOccupancy::percent));
        long completedStays = guest == null || guest.getId() == null ? 0
                : reservations.countCompletedStays(guest.getId());
        return PriceCalculator.calculate(roomType.getBasePrice(), stay, BusinessTime.today(clock), occupancyByNight,
                completedStays, ruleSet);
    }
}
