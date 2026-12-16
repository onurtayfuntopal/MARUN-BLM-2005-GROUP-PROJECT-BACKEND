package com.marun.hotel.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Hotel {
    private final String hotelId;
    private final String name;
    private final String city;
    private final List<Room> rooms = new ArrayList<>();

    public Hotel(String hotelId, String name, String city) {
        this.hotelId = Objects.requireNonNull(hotelId, "Otel kimliği boş olamaz");
        this.name = Objects.requireNonNull(name, "Otel adı boş olamaz");
        this.city = Objects.requireNonNull(city, "Şehir boş olamaz");
    }

    public void addRoom(Room room) {
        Objects.requireNonNull(room, "Oda boş olamaz");
        boolean duplicate = rooms.stream()
                .anyMatch(r -> r.getRoomNumber().equals(room.getRoomNumber()));
        if (duplicate) {
            throw new IllegalArgumentException("Bu oda numarası zaten kayıtlı: " + room.getRoomNumber());
        }
        rooms.add(room);
    }

    public List<Room> getAvailableRooms(LocalDate checkIn, LocalDate checkOut) {
        Room.validateDates(checkIn, checkOut);
        return rooms.stream()
                .filter(r -> r.isAvailable(checkIn, checkOut))
                .toList();
    }

    /** Verilen gecede dolu odaların oranı (0.0 - 1.0). */
    public double getOccupancyRate(LocalDate date) {
        if (rooms.isEmpty()) {
            return 0.0;
        }
        return (double) getOccupiedRoomCount(date) / rooms.size();
    }

    long getOccupiedRoomCount(LocalDate date) {
        return rooms.stream()
                .filter(r -> !r.isAvailable(date, date.plusDays(1)))
                .count();
    }

    public String getHotelId() {
        return hotelId;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    public List<Room> getRooms() {
        return Collections.unmodifiableList(rooms);
    }
}
