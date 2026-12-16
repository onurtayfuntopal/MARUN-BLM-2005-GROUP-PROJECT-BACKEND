package com.marun.hotel.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Room {
    private final String roomNumber;
    private final RoomType type;
    private final BigDecimal basePrice;
    private final int capacity;
    private final List<Reservation> reservations = new ArrayList<>();

    public Room(String roomNumber, RoomType type, BigDecimal basePrice, int capacity) {
        this.roomNumber = Objects.requireNonNull(roomNumber, "Oda numarası boş olamaz");
        this.type = Objects.requireNonNull(type, "Oda tipi boş olamaz");
        this.basePrice = Objects.requireNonNull(basePrice, "Taban fiyat boş olamaz");
        if (basePrice.signum() <= 0) {
            throw new IllegalArgumentException("Taban fiyat pozitif olmalı");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("Kapasite pozitif olmalı");
        }
        this.capacity = capacity;
    }

    /** İptal edilmemiş hiçbir rezervasyonla çakışmıyorsa oda müsaittir. */
    public boolean isAvailable(LocalDate checkIn, LocalDate checkOut) {
        validateDates(checkIn, checkOut);
        return reservations.stream()
                .filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
                .noneMatch(r -> checkIn.isBefore(r.getCheckOutDate())
                        && checkOut.isAfter(r.getCheckInDate()));
    }

    static void validateDates(LocalDate checkIn, LocalDate checkOut) {
        Objects.requireNonNull(checkIn, "Giriş tarihi boş olamaz");
        Objects.requireNonNull(checkOut, "Çıkış tarihi boş olamaz");
        if (!checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("Çıkış tarihi giriş tarihinden sonra olmalı");
        }
    }

    void addReservation(Reservation reservation) {
        reservations.add(reservation);
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public RoomType getType() {
        return type;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public int getCapacity() {
        return capacity;
    }

    public List<Reservation> getReservations() {
        return Collections.unmodifiableList(reservations);
    }
}
