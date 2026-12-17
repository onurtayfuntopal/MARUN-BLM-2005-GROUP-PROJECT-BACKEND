package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.persistence.GuestRepository;
import com.marun.hotel.persistence.HotelChainRepository;
import com.marun.hotel.persistence.HotelRepository;
import com.marun.hotel.persistence.ReservationRepository;
import com.marun.hotel.persistence.RoomRepository;
import com.marun.hotel.persistence.RoomTypeRepository;
import com.marun.hotel.security.Target;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Kayıtları kimliğiyle yükler; yoksa {@code NOT_FOUND}. Yetki hedeflerini de buradan üretir. */
@Component
class Loader {

    private final HotelChainRepository chains;
    private final HotelRepository hotels;
    private final RoomTypeRepository roomTypes;
    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final ReservationRepository reservations;

    Loader(HotelChainRepository chains, HotelRepository hotels, RoomTypeRepository roomTypes, RoomRepository rooms,
           GuestRepository guests, ReservationRepository reservations) {
        this.chains = chains;
        this.hotels = hotels;
        this.roomTypes = roomTypes;
        this.rooms = rooms;
        this.guests = guests;
        this.reservations = reservations;
    }

    HotelChain chain(UUID id) {
        return chains.findById(required(id)).orElseThrow(() -> DomainException.notFound("Zincir"));
    }

    Hotel hotel(UUID id) {
        return hotels.findById(required(id)).orElseThrow(() -> DomainException.notFound("Otel"));
    }

    RoomType roomType(UUID id) {
        return roomTypes.findById(required(id)).orElseThrow(() -> DomainException.notFound("Oda tipi"));
    }

    Room room(UUID id) {
        return rooms.findById(required(id)).orElseThrow(() -> DomainException.notFound("Oda"));
    }

    Guest guest(UUID id) {
        return guests.findById(required(id)).orElseThrow(() -> DomainException.notFound("Misafir"));
    }

    Reservation reservation(UUID id) {
        return reservations.findById(required(id)).orElseThrow(() -> DomainException.notFound("Rezervasyon"));
    }

    /** Ödeme, iptal ve süre dolumu aynı anda gelirse sıraya girsin diye satır kilitli. */
    Reservation reservationForUpdate(UUID id) {
        return reservations.findByIdForUpdate(required(id))
                .orElseThrow(() -> DomainException.notFound("Rezervasyon"));
    }

    static Target target(Hotel hotel) {
        return Target.hotel(hotel.getChain().getId(), hotel.getId());
    }

    /** Rezervasyon hedefi: müşteri yalnızca hesabına bağlı misafir kaydının rezervasyonuna erişir. */
    static Target target(Reservation reservation) {
        Guest guest = reservation.getGuest();
        return Target.reservation(reservation.getHotel().getChain().getId(), reservation.getHotel().getId(),
                guest.getUser() == null ? null : guest.getUser().getId());
    }

    private static UUID required(UUID id) {
        if (id == null) {
            throw DomainException.invalid("Kimlik boş olamaz");
        }
        return id;
    }
}
