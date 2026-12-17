package com.marun.hotel.domain.hotel;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;

/** Fiziksel oda. Oteli, oda tipinden gelir; böylece başka otelin tipine bağlanamaz. */
@Entity
public class Room extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hotel hotel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private RoomType roomType;

    private String roomNumber;
    private int floor;

    @Enumerated(EnumType.STRING)
    private RoomStatus status = RoomStatus.ACTIVE;

    protected Room() {
    }

    public Room(RoomType roomType, String roomNumber, int floor) {
        this.roomType = Checks.required(roomType, "Oda tipi boş olamaz");
        this.hotel = roomType.getHotel();
        this.roomNumber = Checks.text(roomNumber, 20, "Oda numarası");
        this.floor = Checks.range(floor, -5, 200, "Kat");
    }

    public void changeType(RoomType roomType) {
        Checks.required(roomType, "Oda tipi boş olamaz");
        if (!roomType.getHotel().equals(hotel)) {
            throw DomainException.invalid("Oda tipi bu otele ait değil");
        }
        this.roomType = roomType;
    }

    /**
     * Aktif veya gelecek rezervasyonu olan odanın bakıma alınmaması gerekir;
     * bu kontrol servis katmanındadır.
     */
    public void putOutOfService() {
        requireNotPassive();
        status = RoomStatus.OUT_OF_SERVICE;
    }

    public void returnToService() {
        requireNotPassive();
        status = RoomStatus.ACTIVE;
    }

    public void deactivate() {
        status = RoomStatus.PASSIVE;
    }

    public boolean isSellable() {
        return status == RoomStatus.ACTIVE;
    }

    private void requireNotPassive() {
        if (status == RoomStatus.PASSIVE) {
            throw new DomainException(DomainException.INVALID_STATUS, "Kullanımdan kaldırılmış oda");
        }
    }

    public Hotel getHotel() {
        return hotel;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public String getRoomNumber() {
        return roomNumber;
    }

    public int getFloor() {
        return floor;
    }

    public RoomStatus getStatus() {
        return status;
    }
}
