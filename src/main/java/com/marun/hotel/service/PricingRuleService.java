package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.pricing.SeasonRule;
import com.marun.hotel.persistence.PricingRuleDefinitionRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.PricingRuleView;
import java.math.BigDecimal;
import java.time.Month;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fiyat kuralı yönetimi. Zincir kuralı {@code CHAIN_PRICING}, otel kuralı {@code HOTEL_PRICING} yetkisi ister.
 * Aynı kapsamda çakışan sezon veya aynı eşikte ikinci aktif kural tanımlanamaz.
 */
@Service
@Transactional
public class PricingRuleService {

    private final PricingRuleDefinitionRepository rules;
    private final Loader load;
    private final AccessPolicy policy;

    public PricingRuleService(PricingRuleDefinitionRepository rules, Loader load, AccessPolicy policy) {
        this.rules = rules;
        this.load = load;
        this.policy = policy;
    }

    @Transactional(readOnly = true)
    public List<PricingRuleView> chainRules(CurrentUser actor, UUID chainId) {
        policy.require(actor, Permission.CHAIN_PRICING, Target.chain(load.chain(chainId).getId()));
        return rules.findByChainIdAndHotelIsNull(chainId).stream().map(Views::rule).toList();
    }

    @Transactional(readOnly = true)
    public List<PricingRuleView> hotelRules(CurrentUser actor, UUID hotelId) {
        policy.require(actor, Permission.HOTEL_PRICING, Loader.target(load.hotel(hotelId)));
        return rules.findByHotelId(hotelId).stream().map(Views::rule).toList();
    }

    /** @param hotelId boşsa zincirin genel kuralı */
    public PricingRuleView createSeason(CurrentUser actor, UUID chainId, UUID hotelId, Month start, Month end,
                                        BigDecimal multiplier) {
        Scope scope = authorize(actor, chainId, hotelId);
        PricingRuleDefinition rule = PricingRuleDefinition.season(scope.chain(), scope.hotel(), start, end, multiplier);
        checkConflicts(rule);
        return Views.rule(rules.save(rule));
    }

    /** @param hotelId boşsa zincirin genel kuralı */
    public PricingRuleView createThreshold(CurrentUser actor, UUID chainId, UUID hotelId, PricingRuleType type,
                                           int threshold, BigDecimal multiplier) {
        Scope scope = authorize(actor, chainId, hotelId);
        PricingRuleDefinition rule = PricingRuleDefinition.threshold(scope.chain(), scope.hotel(), type, threshold,
                multiplier);
        checkConflicts(rule);
        return Views.rule(rules.save(rule));
    }

    /** Yalnızca yeni hesaplanan fiyatları etkiler; mevcut rezervasyonların fiyatı dondurulmuştur. */
    public PricingRuleView changeMultiplier(CurrentUser actor, UUID ruleId, BigDecimal multiplier) {
        PricingRuleDefinition rule = authorized(actor, ruleId);
        rule.changeMultiplier(multiplier);
        return Views.rule(rule);
    }

    public PricingRuleView setActive(CurrentUser actor, UUID ruleId, boolean active) {
        PricingRuleDefinition rule = authorized(actor, ruleId);
        if (active && !rule.isActive()) {
            checkConflicts(rule);
            rule.activate();
        } else if (!active) {
            rule.deactivate();
        }
        return Views.rule(rule);
    }

    /** Yeni zincire varsayılan kurallar (docs/phases/05-business.md, "Varsayılan kurallar"). */
    void createDefaults(HotelChain chain) {
        rules.saveAll(List.of(
                PricingRuleDefinition.season(chain, null, Month.JUNE, Month.AUGUST, new BigDecimal("1.30")),
                PricingRuleDefinition.threshold(chain, null, PricingRuleType.OCCUPANCY, 80, new BigDecimal("1.25")),
                PricingRuleDefinition.threshold(chain, null, PricingRuleType.EARLY_BOOKING, 30,
                        new BigDecimal("0.90")),
                PricingRuleDefinition.threshold(chain, null, PricingRuleType.LONG_STAY, 7, new BigDecimal("0.92")),
                PricingRuleDefinition.threshold(chain, null, PricingRuleType.LOYALTY, 3, new BigDecimal("0.95"))));
    }

    private void checkConflicts(PricingRuleDefinition candidate) {
        List<PricingRuleDefinition> sameScope = (candidate.getHotel() == null
                ? rules.findByChainIdAndHotelIsNull(candidate.getChain().getId())
                : rules.findByHotelId(candidate.getHotel().getId())).stream()
                .filter(PricingRuleDefinition::isActive)
                .filter(r -> r.getType() == candidate.getType())
                .filter(r -> !r.equals(candidate))
                .toList();
        if (candidate.getType() == PricingRuleType.SEASON) {
            SeasonRule season = asSeason(candidate);
            boolean overlaps = sameScope.stream().map(PricingRuleService::asSeason)
                    .anyMatch(other -> Arrays.stream(Month.values())
                            .anyMatch(m -> season.includes(m) && other.includes(m)));
            if (overlaps) {
                throw DomainException.invalid("Bu aylarla çakışan bir sezon kuralı zaten var");
            }
        } else if (sameScope.stream().anyMatch(r -> Objects.equals(r.getThreshold(), candidate.getThreshold()))) {
            throw DomainException.invalid("Aynı eşikte aktif bir kural zaten var");
        }
    }

    private static SeasonRule asSeason(PricingRuleDefinition rule) {
        return new SeasonRule(rule.getStartMonth(), rule.getEndMonth(), rule.getMultiplier());
    }

    private PricingRuleDefinition authorized(CurrentUser actor, UUID ruleId) {
        PricingRuleDefinition rule = rules.findById(ruleId)
                .orElseThrow(() -> DomainException.notFound("Fiyat kuralı"));
        if (rule.getHotel() == null) {
            policy.require(actor, Permission.CHAIN_PRICING, Target.chain(rule.getChain().getId()));
        } else {
            policy.require(actor, Permission.HOTEL_PRICING, Loader.target(rule.getHotel()));
        }
        return rule;
    }

    private Scope authorize(CurrentUser actor, UUID chainId, UUID hotelId) {
        HotelChain chain = load.chain(chainId);
        if (hotelId == null) {
            policy.require(actor, Permission.CHAIN_PRICING, Target.chain(chain.getId()));
            return new Scope(chain, null);
        }
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_PRICING, Loader.target(hotel));
        if (!hotel.getChain().equals(chain)) {
            throw DomainException.notFound("Otel");
        }
        return new Scope(chain, hotel);
    }

    private record Scope(HotelChain chain, Hotel hotel) {
    }
}
