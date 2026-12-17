package com.marun.hotel.domain;

import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationNight;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Veritabanı olmadan domain nesneleri kurmak için. */
public final class DomainFixtures {

    public static final Instant NOW = Instant.parse("2027-06-01T09:00:00Z");
    public static final LocalDate JUNE_10 = LocalDate.of(2027, 6, 10);
    public static final UUID STAFF = UUID.randomUUID();

    public final HotelChain chain = new HotelChain("Lale Otelleri");
    public final Hotel hotel = new Hotel(chain, "Lale Taksim", "İstanbul", "Beyoğlu", 5);
    public final RoomType standard = new RoomType(hotel, "Standart", new BigDecimal("1000"), 2);
    public final RoomType suite = new RoomType(hotel, "Suit", new BigDecimal("3000"), 4);
    public final Room room101 = new Room(standard, "101", 1);
    public final Room room301 = new Room(suite, "301", 3);
    public final Guest guest = new Guest(chain, "Ayşe Yılmaz", "ayse@example.com", "555 000 00 00");

    public static StayPeriod nights(LocalDate checkIn, int nights) {
        return new StayPeriod(checkIn, checkIn.plusDays(nights));
    }

    public Reservation pending(StayPeriod stay) {
        return new Reservation("R-" + UUID.randomUUID().toString().substring(0, 8), standard, room101, guest, stay, 2,
                NOW.plus(Duration.ofMinutes(15)), STAFF, NOW);
    }

    /** Her gece 1000 TL, isteğe bağlı indirimlerle. */
    public static List<ReservationNight> flatNights(StayPeriod stay) {
        return stay.nightDates().stream()
                .map(d -> new ReservationNight(d, new BigDecimal("1000"), BigDecimal.ONE, BigDecimal.ONE,
                        new BigDecimal("1000")))
                .toList();
    }

    public static ReservationAdjustment discount(PricingRuleType type, String amount) {
        return new ReservationAdjustment(type, new BigDecimal("0.90"), new BigDecimal(amount));
    }

    public Reservation confirmed(StayPeriod stay) {
        Reservation reservation = pending(stay);
        reservation.applyPricing(flatNights(stay), List.of());
        reservation.confirm(STAFF, NOW);
        return reservation;
    }
}
