package com.marun.hotel.domain.hotel;

public enum RoomStatus {
    /** Satışa açık. */
    ACTIVE,
    /** Geçici olarak bakımda; müsaitlikte görünmez. */
    OUT_OF_SERVICE,
    /** Kalıcı olarak kullanımdan kaldırıldı. */
    PASSIVE
}
