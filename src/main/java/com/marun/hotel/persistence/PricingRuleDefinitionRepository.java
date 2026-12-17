package com.marun.hotel.persistence;

import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PricingRuleDefinitionRepository extends JpaRepository<PricingRuleDefinition, UUID> {

    /** Otel için geçerli olabilecek aktif kurallar: zincirin genel kuralları ve otelin kendi kuralları. */
    @Query("""
            SELECT r FROM PricingRuleDefinition r LEFT JOIN FETCH r.hotel h
            WHERE r.active AND r.chain.id = :chainId AND (h IS NULL OR h.id = :hotelId)
            """)
    List<PricingRuleDefinition> findActiveForHotel(@Param("chainId") UUID chainId, @Param("hotelId") UUID hotelId);

    List<PricingRuleDefinition> findByChainId(UUID chainId);

    /** Zincirin genel kuralları (otel kuralları hariç). */
    List<PricingRuleDefinition> findByChainIdAndHotelIsNull(UUID chainId);

    List<PricingRuleDefinition> findByHotelId(UUID hotelId);
}
