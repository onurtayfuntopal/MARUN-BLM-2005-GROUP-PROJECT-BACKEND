package com.marun.hotel.persistence;

import com.marun.hotel.domain.common.RecordStatus;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomStatus;
import com.marun.hotel.domain.reservation.ReservationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Müsaitlik kuralı: oda, tipi ve oteli aktif olmalı; aynı tarihlerde odayı tutan bir rezervasyon bulunmamalı.
 * Odayı tutan rezervasyonlar {@code CONFIRMED}, {@code CHECKED_IN} ve süresi dolmamış {@code PENDING}'dir.
 * Bu kural veritabanındaki {@code ex_reservation_room_dates} kısıtıyla aynı sonucu vermelidir.
 */
public interface RoomRepository extends JpaRepository<Room, UUID> {

    String FREE_ROOM = """
            r.status = :sellable
            AND r.roomType.status = :active
            AND r.hotel.status = :active
            AND NOT EXISTS (
                SELECT 1 FROM Reservation res
                WHERE res.room = r
                  AND res.id <> :exclude
                  AND res.stay.checkIn < :checkOut
                  AND res.stay.checkOut > :checkIn
                  AND (res.status IN :holding OR (res.status = :pending AND res.holdExpiresAt > :now)))
            """;

    /** Hiçbir rezervasyonu hariç tutmamak için. */
    UUID NO_RESERVATION = new UUID(0, 0);

    List<Room> findByHotelIdOrderByRoomNumber(UUID hotelId);

    List<Room> findByRoomTypeIdOrderByRoomNumber(UUID roomTypeId);

    /** Rezervasyon değişikliği için: verilen rezervasyonun kendisi odayı tutmuyor sayılır. */
    default List<Room> findFreeRoomsExcept(UUID roomTypeId, StayPeriod stay, Instant now, UUID reservationId) {
        return findFreeRooms(roomTypeId, stay.checkIn(), stay.checkOut(), now, RoomStatus.ACTIVE, RecordStatus.ACTIVE,
                ReservationStatus.HOLDING_ROOM, ReservationStatus.PENDING, reservationId);
    }

    /** Oda değişikliği için: bu oda, verilen rezervasyon dışında o tarihlerde boş mu? */
    default boolean isRoomFree(Room room, StayPeriod stay, Instant now, UUID exceptReservationId) {
        return findFreeRoomsExcept(room.getRoomType().getId(), stay, now, exceptReservationId).contains(room);
    }

    /** Bakıma alma kontrolü: odada süren veya gelecekteki aktif rezervasyon var mı? */
    @Query("""
            SELECT count(res) > 0 FROM Reservation res
            WHERE res.room.id = :roomId AND res.stay.checkOut > :today
              AND (res.status IN :holding OR (res.status = :pending AND res.holdExpiresAt > :now))
            """)
    boolean hasActiveReservations(@Param("roomId") UUID roomId, @Param("today") LocalDate today,
                                  @Param("now") Instant now,
                                  @Param("holding") Collection<ReservationStatus> holding,
                                  @Param("pending") ReservationStatus pending);

    default boolean hasActiveReservations(UUID roomId, LocalDate today, Instant now) {
        return hasActiveReservations(roomId, today, now, ReservationStatus.HOLDING_ROOM, ReservationStatus.PENDING);
    }

    boolean existsByHotelIdAndRoomNumber(UUID hotelId, String roomNumber);

    /** Oda ataması için: tipe ait boş odalar, numara sırasıyla. */
    default List<Room> findFreeRooms(UUID roomTypeId, StayPeriod stay, Instant now) {
        return findFreeRooms(roomTypeId, stay.checkIn(), stay.checkOut(), now, RoomStatus.ACTIVE, RecordStatus.ACTIVE,
                ReservationStatus.HOLDING_ROOM, ReservationStatus.PENDING, NO_RESERVATION);
    }

    /** Şehirdeki otellerde, kişi sayısına yeten ve boş odası olan tipler. */
    default List<AvailableRoomType> findAvailableInCity(String cityKey, StayPeriod stay, int guests, Instant now) {
        return findAvailableInCity(cityKey, guests, stay.checkIn(), stay.checkOut(), now, RoomStatus.ACTIVE,
                RecordStatus.ACTIVE, ReservationStatus.HOLDING_ROOM, ReservationStatus.PENDING, NO_RESERVATION);
    }

    default List<AvailableRoomType> findAvailableInHotel(UUID hotelId, StayPeriod stay, int guests, Instant now) {
        return findAvailableInHotel(hotelId, guests, stay.checkIn(), stay.checkOut(), now, RoomStatus.ACTIVE,
                RecordStatus.ACTIVE, ReservationStatus.HOLDING_ROOM, ReservationStatus.PENDING, NO_RESERVATION);
    }

    @Query("SELECT r FROM Room r WHERE r.roomType.id = :roomTypeId AND " + FREE_ROOM + " ORDER BY r.roomNumber")
    List<Room> findFreeRooms(@Param("roomTypeId") UUID roomTypeId, @Param("checkIn") LocalDate checkIn,
                             @Param("checkOut") LocalDate checkOut, @Param("now") Instant now,
                             @Param("sellable") RoomStatus sellable, @Param("active") RecordStatus active,
                             @Param("holding") Collection<ReservationStatus> holding,
                             @Param("pending") ReservationStatus pending, @Param("exclude") UUID exclude);

    @Query("""
            SELECT new com.marun.hotel.persistence.AvailableRoomType(r.roomType, COUNT(r))
            FROM Room r
            WHERE r.hotel.cityKey = :cityKey AND r.roomType.capacity >= :guests AND
            """ + FREE_ROOM + """
            GROUP BY r.roomType
            ORDER BY r.roomType.basePrice
            """)
    List<AvailableRoomType> findAvailableInCity(@Param("cityKey") String cityKey, @Param("guests") int guests,
                                                @Param("checkIn") LocalDate checkIn,
                                                @Param("checkOut") LocalDate checkOut, @Param("now") Instant now,
                                                @Param("sellable") RoomStatus sellable,
                                                @Param("active") RecordStatus active,
                                                @Param("holding") Collection<ReservationStatus> holding,
                                                @Param("pending") ReservationStatus pending,
                                             @Param("exclude") UUID exclude);

    @Query("""
            SELECT new com.marun.hotel.persistence.AvailableRoomType(r.roomType, COUNT(r))
            FROM Room r
            WHERE r.hotel.id = :hotelId AND r.roomType.capacity >= :guests AND
            """ + FREE_ROOM + """
            GROUP BY r.roomType
            ORDER BY r.roomType.basePrice
            """)
    List<AvailableRoomType> findAvailableInHotel(@Param("hotelId") UUID hotelId, @Param("guests") int guests,
                                                 @Param("checkIn") LocalDate checkIn,
                                                 @Param("checkOut") LocalDate checkOut, @Param("now") Instant now,
                                                 @Param("sellable") RoomStatus sellable,
                                                 @Param("active") RecordStatus active,
                                                 @Param("holding") Collection<ReservationStatus> holding,
                                                 @Param("pending") ReservationStatus pending,
                                             @Param("exclude") UUID exclude);
}
