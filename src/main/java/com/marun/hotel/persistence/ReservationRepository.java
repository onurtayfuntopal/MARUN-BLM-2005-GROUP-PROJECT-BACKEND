package com.marun.hotel.persistence;

import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findByCode(String code);

    /** FR-07: misafirin rezervasyon geçmişi, en yeni giriş tarihi önce. */
    Page<Reservation> findByGuestIdOrderByStayCheckInDesc(UUID guestId, Pageable pageable);

    /** Sadakat kuralı için tamamlanmış konaklama sayısı. Misafir kaydı zincire ait olduğundan sayım zincir bazındadır. */
    default long countCompletedStays(UUID guestId) {
        return countByGuestIdAndStatus(guestId, ReservationStatus.CHECKED_OUT);
    }

    long countByGuestIdAndStatus(UUID guestId, ReservationStatus status);

    /** Zamanlanmış iş için: süresi dolan ödeme bekleyen rezervasyonlar, eskiden yeniye. */
    default List<Reservation> findExpiredHolds(Instant now, int limit) {
        return findByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAt(ReservationStatus.PENDING, now,
                Limit.of(limit));
    }

    List<Reservation> findByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAt(ReservationStatus status,
                                                                                     Instant now, Limit limit);
}
