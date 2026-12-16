package com.marun.hotel.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public final class Reservation {
    private final String reservationId;
    private final Guest guest;
    private final Hotel hotel;
    private final Room room;
    private final LocalDate checkInDate;
    private final LocalDate checkOutDate;
    private final BigDecimal totalPrice;
    private ReservationStatus status = ReservationStatus.PENDING;

    /** Rezervasyon PENDING olarak açılır ve odayı bu tarihler için hemen tutar. */
    public Reservation(String reservationId, Guest guest, Hotel hotel, Room room,
                       LocalDate checkInDate, LocalDate checkOutDate, BigDecimal totalPrice) {
        this.reservationId = Objects.requireNonNull(reservationId, "Rezervasyon kodu boş olamaz");
        this.guest = Objects.requireNonNull(guest, "Misafir boş olamaz");
        this.hotel = Objects.requireNonNull(hotel, "Otel boş olamaz");
        this.room = Objects.requireNonNull(room, "Oda boş olamaz");
        this.totalPrice = Objects.requireNonNull(totalPrice, "Toplam fiyat boş olamaz");
        if (totalPrice.signum() < 0) {
            throw new IllegalArgumentException("Toplam fiyat negatif olamaz");
        }
        if (!hotel.getRooms().contains(room)) {
            throw new IllegalArgumentException("Oda bu otele ait değil");
        }
        if (!room.isAvailable(checkInDate, checkOutDate)) {
            throw new IllegalStateException("Oda bu tarihlerde müsait değil");
        }
        this.checkInDate = checkInDate;
        this.checkOutDate = checkOutDate;
        room.addReservation(this);
        guest.addReservation(this);
    }

    public void confirm() {
        requireStatus(ReservationStatus.PENDING);
        status = ReservationStatus.CONFIRMED;
    }

    public void cancel() {
        if (status != ReservationStatus.PENDING && status != ReservationStatus.CONFIRMED) {
            throw new IllegalStateException("Bu durumda iptal edilemez: " + status);
        }
        status = ReservationStatus.CANCELLED;
    }

    public void checkIn() {
        requireStatus(ReservationStatus.CONFIRMED);
        status = ReservationStatus.CHECKED_IN;
    }

    public void checkOut() {
        requireStatus(ReservationStatus.CHECKED_IN);
        status = ReservationStatus.CHECKED_OUT;
    }

    private void requireStatus(ReservationStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Beklenen durum " + expected + ", mevcut durum " + status);
        }
    }

    public String getReservationId() {
        return reservationId;
    }

    public Guest getGuest() {
        return guest;
    }

    public Hotel getHotel() {
        return hotel;
    }

    public Room getRoom() {
        return room;
    }

    public LocalDate getCheckInDate() {
        return checkInDate;
    }

    public LocalDate getCheckOutDate() {
        return checkOutDate;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public ReservationStatus getStatus() {
        return status;
    }
}
