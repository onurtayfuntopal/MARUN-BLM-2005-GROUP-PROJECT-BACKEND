package com.marun.hotel.domain.pricing;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Month;

/**
 * Saklanan fiyat kuralı. Hesaplamayı yapan Strategy sınıfları ({@code PricingRule}) Faz 5'te bu kayıtlardan oluşur.
 * Otel boşsa kural tüm zincir içindir.
 */
@Entity
@Table(name = "pricing_rule")
public class PricingRuleDefinition extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private HotelChain chain;

    @ManyToOne(fetch = FetchType.LAZY)
    private Hotel hotel;

    @Enumerated(EnumType.STRING)
    private PricingRuleType type;

    private Integer threshold;
    private Integer startMonth;
    private Integer endMonth;
    private BigDecimal multiplier;
    private boolean active = true;

    protected PricingRuleDefinition() {
    }

    private PricingRuleDefinition(HotelChain chain, Hotel hotel, PricingRuleType type, BigDecimal multiplier) {
        this.chain = Checks.required(chain, "Zincir boş olamaz");
        if (hotel != null && !hotel.getChain().equals(chain)) {
            throw DomainException.invalid("Otel bu zincire ait değil");
        }
        this.hotel = hotel;
        this.type = type;
        changeMultiplier(multiplier);
    }

    /** Başlangıç ayı bitişten sonraysa sezon yıl sonunu aşar (örneğin Aralık–Şubat). */
    public static PricingRuleDefinition season(HotelChain chain, Hotel hotel, Month start, Month end,
                                               BigDecimal multiplier) {
        PricingRuleDefinition rule = new PricingRuleDefinition(chain, hotel, PricingRuleType.SEASON, multiplier);
        rule.startMonth = Checks.required(start, "Başlangıç ayı boş olamaz").getValue();
        rule.endMonth = Checks.required(end, "Bitiş ayı boş olamaz").getValue();
        return rule;
    }

    public static PricingRuleDefinition threshold(HotelChain chain, Hotel hotel, PricingRuleType type, int threshold,
                                                  BigDecimal multiplier) {
        if (Checks.required(type, "Kural türü boş olamaz") == PricingRuleType.SEASON) {
            throw DomainException.invalid("Sezon kuralı ay aralığıyla tanımlanır");
        }
        PricingRuleDefinition rule = new PricingRuleDefinition(chain, hotel, type, multiplier);
        rule.threshold = type == PricingRuleType.OCCUPANCY
                ? Checks.range(threshold, 1, 100, "Doluluk eşiği")
                : Checks.range(threshold, 1, 3650, "Eşik");
        return rule;
    }

    public void changeMultiplier(BigDecimal multiplier) {
        Checks.required(multiplier, "Çarpan boş olamaz");
        if (multiplier.signum() <= 0 || multiplier.compareTo(BigDecimal.TEN) > 0) {
            throw DomainException.invalid("Çarpan 0 ile 10 arasında olmalı");
        }
        this.multiplier = multiplier.setScale(4, RoundingMode.HALF_UP);
    }

    public boolean appliesInMonth(Month month) {
        if (type != PricingRuleType.SEASON) {
            return false;
        }
        int m = month.getValue();
        return startMonth <= endMonth ? m >= startMonth && m <= endMonth : m >= startMonth || m <= endMonth;
    }

    public void deactivate() {
        active = false;
    }

    public void activate() {
        active = true;
    }

    public HotelChain getChain() {
        return chain;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public PricingRuleType getType() {
        return type;
    }

    public Integer getThreshold() {
        return threshold;
    }

    public Month getStartMonth() {
        return startMonth == null ? null : Month.of(startMonth);
    }

    public Month getEndMonth() {
        return endMonth == null ? null : Month.of(endMonth);
    }

    public BigDecimal getMultiplier() {
        return multiplier;
    }

    public boolean isActive() {
        return active;
    }
}
