package com.marun.hotel.persistence;

import com.marun.hotel.domain.reservation.Payment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findByReservationIdOrderByCreatedAt(UUID reservationId);
}
