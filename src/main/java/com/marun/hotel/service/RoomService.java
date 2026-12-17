package com.marun.hotel.service;

import com.marun.hotel.domain.common.BusinessTime;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Amenity;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.persistence.AmenityRepository;
import com.marun.hotel.persistence.RoomRepository;
import com.marun.hotel.persistence.RoomTypeRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.service.Views.RoomTypeView;
import com.marun.hotel.service.Views.RoomView;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Oda tipleri, odalar, özellikler ve bakım durumu. */
@Service
@Transactional
public class RoomService {

    /** @param amenityIds boşsa özellikler değişmez */
    public record RoomTypeDetails(String name, String description, BigDecimal basePrice, int capacity,
                                  Set<UUID> amenityIds) {
    }

    private final RoomTypeRepository roomTypes;
    private final RoomRepository rooms;
    private final AmenityRepository amenities;
    private final Loader load;
    private final AccessPolicy policy;
    private final Clock clock;

    public RoomService(RoomTypeRepository roomTypes, RoomRepository rooms, AmenityRepository amenities, Loader load,
                       AccessPolicy policy, Clock clock) {
        this.roomTypes = roomTypes;
        this.rooms = rooms;
        this.amenities = amenities;
        this.load = load;
        this.policy = policy;
        this.clock = clock;
    }

    // --- Oda tipleri ---

    public RoomTypeView createRoomType(CurrentUser actor, UUID hotelId, RoomTypeDetails details) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(hotel));
        RoomType type = new RoomType(hotel, details.name(), details.basePrice(), details.capacity());
        applyDetails(type, details);
        return Views.roomType(roomTypes.save(type));
    }

    /** Fiyat değişikliği yalnızca yeni rezervasyonları etkiler; mevcutların gece fiyatları dondurulmuştur. */
    public RoomTypeView updateRoomType(CurrentUser actor, UUID roomTypeId, RoomTypeDetails details) {
        RoomType type = load.roomType(roomTypeId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(type.getHotel()));
        type.rename(details.name());
        type.changePrice(details.basePrice());
        type.changeCapacity(details.capacity());
        applyDetails(type, details);
        return Views.roomType(type);
    }

    public RoomTypeView setRoomTypeActive(CurrentUser actor, UUID roomTypeId, boolean active) {
        RoomType type = load.roomType(roomTypeId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(type.getHotel()));
        if (active) {
            type.activate();
        } else {
            type.deactivate();
        }
        return Views.roomType(type);
    }

    /** Herkese açık: otelin satıştaki oda tipleri. */
    @Transactional(readOnly = true)
    public List<RoomTypeView> roomTypes(UUID hotelId) {
        return roomTypes.findByHotelIdOrderByBasePrice(hotelId).stream().filter(RoomType::isActive)
                .map(Views::roomType).toList();
    }

    /** Personel: pasifler dahil otelin bütün oda tipleri. */
    @Transactional(readOnly = true)
    public List<RoomTypeView> roomTypesForStaff(CurrentUser actor, UUID hotelId) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(hotel));
        return roomTypes.findByHotelIdOrderByBasePrice(hotelId).stream().map(Views::roomType).toList();
    }

    /** Personel: pasif olsa da bir oda tipi. */
    @Transactional(readOnly = true)
    public RoomTypeView roomTypeForStaff(CurrentUser actor, UUID roomTypeId) {
        RoomType type = load.roomType(roomTypeId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(type.getHotel()));
        return Views.roomType(type);
    }

    @Transactional(readOnly = true)
    public List<Views.AmenityView> amenities() {
        return amenities.findAllByOrderByName().stream().map(a -> new Views.AmenityView(a.getId(), a.getName()))
                .toList();
    }

    // --- Odalar ---

    /** Oda tipi verilen otele ait olmalı. */
    public RoomView createRoom(CurrentUser actor, UUID hotelId, UUID roomTypeId, String roomNumber, int floor) {
        RoomType type = load.roomType(roomTypeId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(type.getHotel()));
        if (!type.getHotel().getId().equals(hotelId)) {
            throw DomainException.notFound("Oda tipi");
        }
        return createRoom(actor, roomTypeId, roomNumber, floor);
    }

    public RoomView createRoom(CurrentUser actor, UUID roomTypeId, String roomNumber, int floor) {
        RoomType type = load.roomType(roomTypeId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(type.getHotel()));
        Room room = new Room(type, roomNumber, floor);
        if (rooms.existsByHotelIdAndRoomNumber(type.getHotel().getId(), room.getRoomNumber())) {
            throw DomainException.invalid("Bu otelde " + room.getRoomNumber() + " numaralı oda zaten var");
        }
        return Views.room(rooms.save(room));
    }

    /** Süren veya gelecekteki rezervasyonu olan odanın tipi değiştirilemez; satılan tiple uyumsuz kalırdı. */
    public RoomView changeRoomType(CurrentUser actor, UUID roomId, UUID newRoomTypeId) {
        Room room = load.room(roomId);
        policy.require(actor, Permission.HOTEL_EDIT, Loader.target(room.getHotel()));
        requireNoActiveReservations(room, "Rezervasyonu olan odanın tipi değiştirilemez");
        room.changeType(load.roomType(newRoomTypeId));
        return Views.room(room);
    }

    /** Süren veya gelecekteki rezervasyonu olan oda bakıma alınamaz; önce rezervasyonlar başka odaya taşınır. */
    public RoomView putOutOfService(CurrentUser actor, UUID roomId) {
        Room room = load.room(roomId);
        policy.require(actor, Permission.ROOM_MAINTENANCE, Loader.target(room.getHotel()));
        requireNoActiveReservations(room, "Odada süren veya gelecek rezervasyon var; önce başka odaya taşınmalı");
        room.putOutOfService();
        return Views.room(room);
    }

    public RoomView returnToService(CurrentUser actor, UUID roomId) {
        Room room = load.room(roomId);
        policy.require(actor, Permission.ROOM_MAINTENANCE, Loader.target(room.getHotel()));
        room.returnToService();
        return Views.room(room);
    }

    /** Personel: otelin bütün odaları ve durumları. */
    @Transactional(readOnly = true)
    public List<RoomView> rooms(CurrentUser actor, UUID hotelId) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.ROOM_MAINTENANCE, Loader.target(hotel));
        return rooms.findByHotelIdOrderByRoomNumber(hotelId).stream().map(Views::room).toList();
    }

    private void requireNoActiveReservations(Room room, String message) {
        if (rooms.hasActiveReservations(room.getId(), BusinessTime.today(clock), clock.instant())) {
            throw new DomainException(DomainException.INVALID_STATUS, message);
        }
    }

    private void applyDetails(RoomType type, RoomTypeDetails details) {
        type.describe(details.description());
        if (details.amenityIds() != null) {
            List<Amenity> found = amenities.findAllById(details.amenityIds());
            if (found.size() != details.amenityIds().size()) {
                throw DomainException.invalid("Bilinmeyen oda özelliği");
            }
            type.replaceAmenities(found);
        }
    }
}
