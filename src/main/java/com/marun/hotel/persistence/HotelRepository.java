package com.marun.hotel.persistence;

import com.marun.hotel.domain.common.RecordStatus;
import com.marun.hotel.domain.hotel.CityKey;
import com.marun.hotel.domain.hotel.Hotel;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HotelRepository extends JpaRepository<Hotel, UUID> {

    /** FR-02: "İzmir", "izmir" ve "IZMIR" aynı sonucu verir. */
    default List<Hotel> findActiveByCity(String city) {
        return findByCityKeyAndStatusOrderByName(CityKey.of(city), RecordStatus.ACTIVE);
    }

    List<Hotel> findByCityKeyAndStatusOrderByName(String cityKey, RecordStatus status);

    List<Hotel> findByChainIdOrderByName(UUID chainId);
}
