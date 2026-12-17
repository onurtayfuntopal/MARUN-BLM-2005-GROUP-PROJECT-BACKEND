package com.marun.hotel.persistence;

import com.marun.hotel.domain.hotel.Amenity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AmenityRepository extends JpaRepository<Amenity, UUID> {

    List<Amenity> findAllByOrderByName();
}
