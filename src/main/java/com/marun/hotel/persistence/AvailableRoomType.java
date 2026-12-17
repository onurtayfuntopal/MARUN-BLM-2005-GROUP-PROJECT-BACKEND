package com.marun.hotel.persistence;

import com.marun.hotel.domain.hotel.RoomType;

/** Müsaitlik sonucu: tip ve o tarihlerde boş oda sayısı. */
public record AvailableRoomType(RoomType roomType, long freeRooms) {
}
