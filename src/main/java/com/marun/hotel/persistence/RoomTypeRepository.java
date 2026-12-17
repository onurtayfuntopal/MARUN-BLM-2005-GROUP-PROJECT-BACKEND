package com.marun.hotel.persistence;

import com.marun.hotel.domain.hotel.RoomType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomTypeRepository extends JpaRepository<RoomType, UUID> {

    List<RoomType> findByHotelIdOrderByBasePrice(UUID hotelId);
}
