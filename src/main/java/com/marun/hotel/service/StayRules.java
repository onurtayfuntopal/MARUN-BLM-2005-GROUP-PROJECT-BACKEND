package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.hotel.RoomType;
import java.time.LocalDate;

/** Arama, teklif ve rezervasyonda ortak tarih kuralları. */
final class StayRules {

    static final int MAX_NIGHTS = 30;
    static final int MAX_DAYS_AHEAD = 365;

    private StayRules() {
    }

    static StayPeriod validate(LocalDate checkIn, LocalDate checkOut, LocalDate today) {
        if (checkIn == null || checkOut == null) {
            throw DomainException.invalid("Giriş ve çıkış tarihi seçilmeli");
        }
        StayPeriod stay = new StayPeriod(checkIn, checkOut);
        if (checkIn.isBefore(today)) {
            throw DomainException.invalid("Giriş tarihi geçmişte olamaz");
        }
        if (checkIn.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw DomainException.invalid("Giriş en fazla " + MAX_DAYS_AHEAD + " gün sonrası için yapılabilir");
        }
        if (stay.nights() > MAX_NIGHTS) {
            throw DomainException.invalid("Konaklama en fazla " + MAX_NIGHTS + " gece olabilir");
        }
        return stay;
    }

    static void validateGuests(int guests) {
        if (guests < 1) {
            throw DomainException.invalid("Kişi sayısı en az 1 olmalı");
        }
        if (guests > RoomType.MAX_CAPACITY) {
            throw DomainException.invalid("Kişi sayısı en fazla " + RoomType.MAX_CAPACITY + " olabilir");
        }
    }
}
