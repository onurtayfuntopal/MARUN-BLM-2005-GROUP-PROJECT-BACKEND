package com.marun.hotel.persistence;

import com.marun.hotel.domain.media.MediaFile;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaFileRepository extends JpaRepository<MediaFile, UUID> {

    /** Otelin kendi görselleri; oda tipi görselleri hariç. */
    List<MediaFile> findByHotelIdAndRoomTypeIsNullOrderBySortOrderAscCreatedAtAsc(UUID hotelId);

    List<MediaFile> findByRoomTypeIdOrderBySortOrderAscCreatedAtAsc(UUID roomTypeId);

    /** Aynı sahibin (otel veya oda tipi) görselleri, gösterim sırasıyla. */
    default List<MediaFile> findSiblings(MediaFile file) {
        return file.isHotelImage()
                ? findByHotelIdAndRoomTypeIsNullOrderBySortOrderAscCreatedAtAsc(file.getHotel().getId())
                : findByRoomTypeIdOrderBySortOrderAscCreatedAtAsc(file.getRoomType().getId());
    }
}
