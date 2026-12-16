package com.marun.hotel.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class HotelChain {
    private final String name;
    private final List<Hotel> hotels = new ArrayList<>();

    public HotelChain(String name) {
        this.name = Objects.requireNonNull(name, "Zincir adı boş olamaz");
    }

    public void addHotel(Hotel hotel) {
        Objects.requireNonNull(hotel, "Otel boş olamaz");
        boolean duplicate = hotels.stream()
                .anyMatch(h -> h.getHotelId().equals(hotel.getHotelId()));
        if (duplicate) {
            throw new IllegalArgumentException("Bu otel kimliği zaten kayıtlı: " + hotel.getHotelId());
        }
        hotels.add(hotel);
    }

    public List<Hotel> findHotelsByCity(String city) {
        return hotels.stream()
                .filter(h -> h.getCity().equalsIgnoreCase(city))
                .toList();
    }

    /** Zincirdeki tüm odalar üzerinden verilen gecenin doluluk oranı (0.0 - 1.0). */
    public double getTotalOccupancyRate(LocalDate date) {
        long total = hotels.stream().mapToLong(h -> h.getRooms().size()).sum();
        if (total == 0) {
            return 0.0;
        }
        long occupied = hotels.stream().mapToLong(h -> h.getOccupiedRoomCount(date)).sum();
        return (double) occupied / total;
    }

    public String getName() {
        return name;
    }

    public List<Hotel> getHotels() {
        return Collections.unmodifiableList(hotels);
    }
}
