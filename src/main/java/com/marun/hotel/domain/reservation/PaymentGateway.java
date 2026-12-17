package com.marun.hotel.domain.reservation;

import java.math.BigDecimal;

/** Ödeme sağlayıcısı. Bu projede yalnızca simülasyon uygulaması vardır; gerçek sağlayıcı aynı arayüzle eklenir. */
public interface PaymentGateway {

    Result charge(BigDecimal amount, PaymentScenario scenario, String idempotencyKey);

    Result refund(BigDecimal amount, String idempotencyKey);

    record Result(boolean succeeded, String reference) {
    }
}
