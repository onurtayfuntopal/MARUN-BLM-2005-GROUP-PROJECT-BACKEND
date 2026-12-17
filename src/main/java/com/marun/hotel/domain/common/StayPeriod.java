package com.marun.hotel.domain.common;

import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Giriş ve çıkış günü. Çıkış günü konaklamaya dahil değildir:
 * 10–13 Haziran üç gecedir ve 13 Haziran'da başka bir misafir girebilir.
 */
@Embeddable
public record StayPeriod(LocalDate checkIn, LocalDate checkOut) {

    public StayPeriod {
        Checks.required(checkIn, "Giriş tarihi boş olamaz");
        Checks.required(checkOut, "Çıkış tarihi boş olamaz");
        if (!checkOut.isAfter(checkIn)) {
            throw DomainException.invalid("Çıkış tarihi giriş tarihinden sonra olmalı");
        }
    }

    public int nights() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public List<LocalDate> nightDates() {
        return checkIn.datesUntil(checkOut).toList();
    }

    /** Verilen gece bu konaklamaya dahil mi? */
    public boolean includesNight(LocalDate night) {
        return !night.isBefore(checkIn) && night.isBefore(checkOut);
    }

    public boolean overlaps(StayPeriod other) {
        return checkIn.isBefore(other.checkOut) && other.checkIn.isBefore(checkOut);
    }
}
