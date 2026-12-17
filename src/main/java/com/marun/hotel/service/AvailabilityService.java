package com.marun.hotel.service;

import com.marun.hotel.domain.common.BusinessTime;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.CityKey;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.persistence.AvailableRoomType;
import com.marun.hotel.persistence.GuestRepository;
import com.marun.hotel.persistence.RoomRepository;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.Views.HotelView;
import com.marun.hotel.service.Views.RoomTypeView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Herkese açık arama ve fiyat teklifi (FR-03, FR-04). Giriş yapmış müşteriye sadakat indirimi de yansır. */
@Service
@Transactional(readOnly = true)
public class AvailabilityService {

    /** Bir oda tipi için teklif: kaç oda boş ve bu tarihlerde fiyat dökümü. */
    public record Offer(HotelView hotel, RoomTypeView roomType, long freeRooms, PriceQuote quote) {
    }

    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final PricingService pricing;
    private final Loader load;
    private final Clock clock;

    public AvailabilityService(RoomRepository rooms, GuestRepository guests, PricingService pricing, Loader load,
                               Clock clock) {
        this.rooms = rooms;
        this.guests = guests;
        this.pricing = pricing;
        this.load = load;
        this.clock = clock;
    }

    /** @param actor giriş yapılmamışsa boş */
    public List<Offer> searchCity(CurrentUser actor, String city, LocalDate checkIn, LocalDate checkOut, int guests) {
        StayPeriod stay = validate(checkIn, checkOut, guests);
        return offers(actor, rooms.findAvailableInCity(CityKey.of(city), stay, guests, clock.instant()), stay);
    }

    /** @param actor giriş yapılmamışsa boş */
    public List<Offer> searchHotel(CurrentUser actor, UUID hotelId, LocalDate checkIn, LocalDate checkOut,
                                   int guests) {
        StayPeriod stay = validate(checkIn, checkOut, guests);
        return offers(actor, rooms.findAvailableInHotel(hotelId, stay, guests, clock.instant()), stay);
    }

    /** Ayrıntılı fiyat dökümü. Boş oda olup olmadığına bakmaz; onu rezervasyon kontrol eder. */
    public PriceQuote quote(CurrentUser actor, UUID roomTypeId, LocalDate checkIn, LocalDate checkOut, int guests) {
        StayPeriod stay = validate(checkIn, checkOut, guests);
        RoomType roomType = load.roomType(roomTypeId);
        if (!roomType.isActive() || !roomType.getHotel().isActive() || !roomType.getHotel().getChain().isActive()) {
            throw DomainException.notFound("Oda tipi");
        }
        if (!roomType.fits(guests)) {
            throw DomainException.invalid("Kişi sayısı oda kapasitesini aşıyor");
        }
        return pricing.quote(roomType, stay, guestOf(actor, roomType.getHotel().getChain()), null);
    }

    private List<Offer> offers(CurrentUser actor, List<AvailableRoomType> available, StayPeriod stay) {
        return available.stream()
                .filter(a -> a.roomType().getHotel().getChain().isActive())
                .map(a -> new Offer(Views.hotel(a.roomType().getHotel()), Views.roomType(a.roomType()), a.freeRooms(),
                        pricing.quote(a.roomType(), stay, guestOf(actor, a.roomType().getHotel().getChain()), null)))
                .toList();
    }

    private Guest guestOf(CurrentUser actor, HotelChain chain) {
        return actor == null ? null : guests.findByChainIdAndUserId(chain.getId(), actor.id()).orElse(null);
    }

    private StayPeriod validate(LocalDate checkIn, LocalDate checkOut, int guests) {
        StayRules.validateGuests(guests);
        return StayRules.validate(checkIn, checkOut, BusinessTime.today(clock));
    }
}
