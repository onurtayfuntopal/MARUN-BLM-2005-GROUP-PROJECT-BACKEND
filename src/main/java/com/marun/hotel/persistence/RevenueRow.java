package com.marun.hotel.persistence;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

/** Bir otelin bir aydaki geliri. Ay, ödemenin Türkiye saatiyle yapıldığı aydır. */
public record RevenueRow(UUID hotelId, String hotelName, YearMonth month, BigDecimal charged, BigDecimal refunded) {

    public BigDecimal net() {
        return charged.subtract(refunded);
    }
}
