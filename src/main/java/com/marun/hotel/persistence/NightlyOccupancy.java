package com.marun.hotel.persistence;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Bir gecenin doluluğu. Oran 0 ile 1 arasındadır; satışa açık oda yoksa 0'dır. */
public record NightlyOccupancy(LocalDate night, long occupiedRooms, long sellableRooms) {

    public BigDecimal rate() {
        if (sellableRooms == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(Math.min(occupiedRooms, sellableRooms))
                .divide(BigDecimal.valueOf(sellableRooms), 4, RoundingMode.HALF_UP);
    }

    /** Yüzde olarak; fiyat kuralındaki doluluk eşiğiyle karşılaştırılır. */
    public int percent() {
        return rate().movePointRight(2).setScale(0, RoundingMode.DOWN).intValue();
    }
}
