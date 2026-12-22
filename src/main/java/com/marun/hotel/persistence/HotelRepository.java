package com.marun.hotel.persistence;

import com.marun.hotel.domain.common.RecordStatus;
import com.marun.hotel.domain.hotel.CityKey;
import com.marun.hotel.domain.hotel.Hotel;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HotelRepository extends JpaRepository<Hotel, UUID> {

    /** FR-02: "İzmir", "izmir" ve "IZMIR" aynı sonucu verir. */
    default List<Hotel> findActiveByCity(String city) {
        return findByCityKeyAndStatusOrderByName(CityKey.of(city), RecordStatus.ACTIVE);
    }

    List<Hotel> findByCityKeyAndStatusOrderByName(String cityKey, RecordStatus status);

    /** Herkese açık liste: tüm aktif oteller. */
    default List<Hotel> findActive() {
        return findByStatusOrderByCityKeyAscNameAsc(RecordStatus.ACTIVE);
    }

    List<Hotel> findByStatusOrderByCityKeyAscNameAsc(RecordStatus status);

    List<Hotel> findByChainIdOrderByName(UUID chainId);

    /** Yönetim listesi: süper admin hepsini, diğerleri verilen zincir ve otelleri görür. Pasifler dahil. */
    @Query("""
            SELECT h FROM Hotel h JOIN FETCH h.chain c
            WHERE :all = true OR c.id IN :chainIds OR h.id IN :hotelIds
            ORDER BY c.name, h.name
            """)
    List<Hotel> findVisible(@Param("all") boolean all, @Param("chainIds") java.util.Collection<UUID> chainIds,
                            @Param("hotelIds") java.util.Collection<UUID> hotelIds);

    /**
     * Oteli satır kilidiyle okur. Aynı otel için eş zamanlı işlemleri sıraya sokar
     * (örneğin iki yükleme birlikte görsel sınırını aşmasın).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Hotel h WHERE h.id = :id")
    Optional<Hotel> findByIdForUpdate(@Param("id") UUID id);
}
