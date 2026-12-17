package com.marun.hotel.persistence;

import com.marun.hotel.domain.media.MediaFile;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaFileRepository extends JpaRepository<MediaFile, UUID> {

    /** Otelin kendi görselleri; oda tipi görselleri hariç. */
    List<MediaFile> findByHotelIdAndRoomTypeIsNullOrderBySortOrder(UUID hotelId);

    List<MediaFile> findByRoomTypeIdOrderBySortOrder(UUID roomTypeId);

    long countByHotelIdAndRoomTypeIsNull(UUID hotelId);

    long countByRoomTypeId(UUID roomTypeId);
}
