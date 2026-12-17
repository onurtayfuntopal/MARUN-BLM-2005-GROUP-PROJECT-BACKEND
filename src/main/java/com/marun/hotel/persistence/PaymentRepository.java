package com.marun.hotel.persistence;

import com.marun.hotel.domain.reservation.Payment;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findByReservationIdOrderByCreatedAt(UUID reservationId);

    /** Rezervasyon için elde kalan tutar: başarılı tahsilatlar − başarılı iadeler. */
    @Query("""
            SELECT coalesce(sum(CASE WHEN p.type = com.marun.hotel.domain.reservation.PaymentType.CHARGE
                                     THEN p.amount ELSE -p.amount END), 0)
            FROM Payment p
            WHERE p.reservation.id = :reservationId
              AND p.status = com.marun.hotel.domain.reservation.PaymentStatus.SUCCEEDED
            """)
    BigDecimal netPaid(@Param("reservationId") UUID reservationId);
}
