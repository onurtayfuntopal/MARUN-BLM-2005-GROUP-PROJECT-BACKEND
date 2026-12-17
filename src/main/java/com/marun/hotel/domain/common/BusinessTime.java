package com.marun.hotel.domain.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** İş kurallarının saat dilimi. Veritabanında zaman UTC saklanır; gün ve saat hesapları Türkiye saatiyle yapılır. */
public final class BusinessTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private BusinessTime() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), ZONE);
    }

    public static LocalDate dateOf(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }

    public static Instant at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(ZONE).toInstant();
    }
}
