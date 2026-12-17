package com.marun.hotel.service;

import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Amenity;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomStatus;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.Payment;
import com.marun.hotel.domain.reservation.PaymentStatus;
import com.marun.hotel.domain.reservation.PaymentType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationHistory;
import com.marun.hotel.domain.reservation.ReservationNight;
import com.marun.hotel.domain.reservation.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Month;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Servislerin dışarıya verdiği sonuç nesneleri. Entity servis katmanının dışına çıkmaz. */
public final class Views {

    private Views() {
    }

    public record ChainView(UUID id, String name, boolean active) {
    }

    public record HotelView(UUID id, UUID chainId, String chainName, String name, String city, String address,
                            String phone, String email, int starRating, LocalTime checkInTime,
                            LocalTime checkOutTime, boolean active) {
    }

    public record RoomTypeView(UUID id, UUID hotelId, String name, String description, BigDecimal basePrice,
                               int capacity, boolean active, List<String> amenities) {
    }

    public record AmenityView(UUID id, String name) {
    }

    public record RoomView(UUID id, UUID hotelId, UUID roomTypeId, String roomTypeName, String roomNumber, int floor,
                           RoomStatus status) {
    }

    public record GuestView(UUID id, UUID chainId, String fullName, String email, String phone, UUID userId) {
    }

    public record PricingRuleView(UUID id, UUID chainId, UUID hotelId, PricingRuleType type, Integer threshold,
                                  Month startMonth, Month endMonth, BigDecimal multiplier, boolean active) {
    }

    public record HistoryEntry(ReservationStatus from, ReservationStatus to, UUID changedBy, Instant changedAt,
                               String note) {
    }

    /** @param paid elde kalan tutar: başarılı tahsilatlar − iadeler */
    public record ReservationView(UUID id, String code, UUID hotelId, String hotelName, UUID roomTypeId,
                                  String roomTypeName, UUID roomId, String roomNumber, UUID guestId, String guestName,
                                  LocalDate checkIn, LocalDate checkOut, int guestCount, ReservationStatus status,
                                  BigDecimal subtotal, BigDecimal total, BigDecimal paid, Instant holdExpiresAt,
                                  Instant actualCheckInAt, Instant actualCheckOutAt,
                                  List<ReservationNight> nights, List<ReservationAdjustment> adjustments,
                                  List<HistoryEntry> history) {
    }

    public record PaymentView(UUID id, UUID reservationId, PaymentType type, BigDecimal amount, PaymentStatus status,
                              String providerRef, Instant createdAt) {

        public boolean succeeded() {
            return status == PaymentStatus.SUCCEEDED;
        }
    }

    /**
     * @param fee    kesilen tutar
     * @param refund iade edilen tutar
     */
    public record CancellationResult(ReservationView reservation, BigDecimal fee, BigDecimal refund) {
    }

    public record DailyList(UUID hotelId, LocalDate date, List<ReservationView> arrivals,
                            List<ReservationView> departures, List<ReservationView> inHouse) {
    }

    static ChainView chain(HotelChain c) {
        return new ChainView(c.getId(), c.getName(), c.isActive());
    }

    static HotelView hotel(Hotel h) {
        return new HotelView(h.getId(), h.getChain().getId(), h.getChain().getName(), h.getName(), h.getCity(),
                h.getAddress(), h.getPhone(), h.getEmail(), h.getStarRating(), h.getCheckInTime(),
                h.getCheckOutTime(), h.isActive());
    }

    static RoomTypeView roomType(RoomType t) {
        return new RoomTypeView(t.getId(), t.getHotel().getId(), t.getName(), t.getDescription(), t.getBasePrice(),
                t.getCapacity(), t.isActive(), t.getAmenities().stream().map(Amenity::getName).sorted().toList());
    }

    static RoomView room(Room r) {
        return new RoomView(r.getId(), r.getHotel().getId(), r.getRoomType().getId(), r.getRoomType().getName(),
                r.getRoomNumber(), r.getFloor(), r.getStatus());
    }

    static GuestView guest(Guest g) {
        return new GuestView(g.getId(), g.getChain().getId(), g.getFullName(), g.getEmail(), g.getPhone(),
                g.getUser() == null ? null : g.getUser().getId());
    }

    static PricingRuleView rule(PricingRuleDefinition r) {
        return new PricingRuleView(r.getId(), r.getChain().getId(), r.getHotel() == null ? null : r.getHotel().getId(),
                r.getType(), r.getThreshold(), r.getStartMonth(), r.getEndMonth(), r.getMultiplier(), r.isActive());
    }

    static ReservationView reservation(Reservation r, BigDecimal paid) {
        List<HistoryEntry> history = r.getHistory().stream()
                .sorted(Comparator.comparing(ReservationHistory::getChangedAt))
                .map(h -> new HistoryEntry(h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getChangedAt(),
                        h.getNote()))
                .toList();
        return new ReservationView(r.getId(), r.getCode(), r.getHotel().getId(), r.getHotel().getName(),
                r.getRoomType().getId(), r.getRoomType().getName(), r.getRoom().getId(), r.getRoom().getRoomNumber(),
                r.getGuest().getId(), r.getGuest().getFullName(), r.getStay().checkIn(), r.getStay().checkOut(),
                r.getGuestCount(), r.getStatus(), r.getSubtotal(), r.getTotalPrice(), paid, r.getHoldExpiresAt(),
                r.getActualCheckInAt(), r.getActualCheckOutAt(),
                List.copyOf(r.getNights()), List.copyOf(r.getAdjustments()), history);
    }

    static PaymentView payment(Payment p) {
        return new PaymentView(p.getId(), p.getReservation().getId(), p.getType(), p.getAmount(), p.getStatus(),
                p.getProviderRef(), p.getCreatedAt());
    }
}
