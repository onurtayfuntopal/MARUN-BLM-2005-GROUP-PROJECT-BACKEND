package com.marun.hotel.domain.reservation;

import java.util.Set;

public enum ReservationStatus {
    /** Ödeme bekleniyor; oda süre dolana kadar tutulur. */
    PENDING,
    CONFIRMED,
    CHECKED_IN,
    CHECKED_OUT,
    CANCELLED,
    NO_SHOW;

    /**
     * Odayı süresiz tutan durumlar. {@code PENDING} ise yalnızca bekleme süresi dolana kadar tutar.
     * Veritabanındaki {@code ex_reservation_room_dates} kısıtıyla uyumlu olmalı.
     */
    public static final Set<ReservationStatus> HOLDING_ROOM = Set.of(CONFIRMED, CHECKED_IN);

    public boolean isClosed() {
        return this == CHECKED_OUT || this == CANCELLED || this == NO_SHOW;
    }
}
