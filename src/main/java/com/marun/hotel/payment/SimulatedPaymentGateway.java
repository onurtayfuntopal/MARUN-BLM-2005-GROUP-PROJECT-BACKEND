package com.marun.hotel.payment;

import com.marun.hotel.domain.reservation.PaymentGateway;
import com.marun.hotel.domain.reservation.PaymentScenario;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Ödeme simülasyonu. Kart bilgisi alınmaz; sonucu istemcinin seçtiği senaryo belirler. İadeler her zaman başarılıdır.
 */
@Component
public class SimulatedPaymentGateway implements PaymentGateway {

    @Override
    public Result charge(BigDecimal amount, PaymentScenario scenario, String idempotencyKey) {
        return new Result(scenario == PaymentScenario.SUCCESS, "SIM-" + UUID.randomUUID());
    }

    @Override
    public Result refund(BigDecimal amount, String idempotencyKey) {
        return new Result(true, "SIM-" + UUID.randomUUID());
    }
}
