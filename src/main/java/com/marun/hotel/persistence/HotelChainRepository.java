package com.marun.hotel.persistence;

import java.util.List;
import com.marun.hotel.domain.hotel.HotelChain;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HotelChainRepository extends JpaRepository<HotelChain, UUID> {

    boolean existsByNameIgnoreCase(String name);

    List<HotelChain> findAllByOrderByName();

    List<HotelChain> findByIdInOrderByName(java.util.Collection<UUID> ids);
}
