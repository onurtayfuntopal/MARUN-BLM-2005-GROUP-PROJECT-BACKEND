package com.marun.hotel.domain.pricing;

import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationNight;
import java.math.BigDecimal;
import java.util.List;

/** Fiyat dökümü: geceler, ara toplam, sırayla uygulanan indirimler ve toplam. */
public record PriceQuote(List<ReservationNight> nights, BigDecimal subtotal, List<ReservationAdjustment> adjustments,
                         BigDecimal total) {

    public PriceQuote {
        nights = List.copyOf(nights);
        adjustments = List.copyOf(adjustments);
    }
}
