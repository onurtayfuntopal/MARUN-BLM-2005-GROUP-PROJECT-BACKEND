package com.marun.hotel.persistence;

import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findByCode(String code);

    /**
     * Rezervasyonu satır kilidiyle okur. Ödeme, iptal ve süre dolumu aynı satırı kilitler; aynı anda gelirlerse
     * ilk gelen kazanır.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") UUID id);

    /** FR-07: misafirin rezervasyon geçmişi, en yeni giriş tarihi önce. */
    Page<Reservation> findByGuestIdOrderByStayCheckInDesc(UUID guestId, Pageable pageable);

    /** Müşterinin bütün zincirlerdeki rezervasyonları (misafir kayıtları hesabına bağlı olanlar). */
    Page<Reservation> findByGuestUserIdOrderByStayCheckInDesc(UUID userId, Pageable pageable);

    /** Otelin, tarih aralığıyla kesişen rezervasyonları. */
    @Query("""
            SELECT r FROM Reservation r
            WHERE r.hotel.id = :hotelId AND r.stay.checkIn < :to AND r.stay.checkOut > :from
            ORDER BY r.stay.checkIn, r.code
            """)
    List<Reservation> findForHotel(@Param("hotelId") UUID hotelId, @Param("from") LocalDate from,
                                   @Param("to") LocalDate to);

    /** Günlük liste: o gün girişi olanlar. ("CheckIn" türetilmiş sorguda "In" operatörü sanılır, sorgu açık yazıldı.) */
    @Query("""
            SELECT r FROM Reservation r
            WHERE r.hotel.id = :hotelId AND r.status = :status AND r.stay.checkIn = :day
            ORDER BY r.code
            """)
    List<Reservation> findArrivals(@Param("hotelId") UUID hotelId, @Param("status") ReservationStatus status,
                                   @Param("day") LocalDate day);

    /** Günlük liste: o gün çıkışı olanlar. */
    @Query("""
            SELECT r FROM Reservation r
            WHERE r.hotel.id = :hotelId AND r.status = :status AND r.stay.checkOut = :day
            ORDER BY r.code
            """)
    List<Reservation> findDepartures(@Param("hotelId") UUID hotelId, @Param("status") ReservationStatus status,
                                     @Param("day") LocalDate day);

    List<Reservation> findByHotelIdAndStatusOrderByCode(UUID hotelId, ReservationStatus status);

    boolean existsByRoomIdAndStatus(UUID roomId, ReservationStatus status);

    /** Sadakat kuralı için tamamlanmış konaklama sayısı. Misafir kaydı zincire ait olduğundan sayım zincir bazındadır. */
    default long countCompletedStays(UUID guestId) {
        return countByGuestIdAndStatus(guestId, ReservationStatus.CHECKED_OUT);
    }

    long countByGuestIdAndStatus(UUID guestId, ReservationStatus status);

    /**
     * Bir oda tipinin odalarında, verilen tarihlerle kesişen ve ödeme süresi dolmuş rezervasyonlar, kilitli.
     * Bunlar çifte rezervasyon kısıtına hâlâ takılır; yeni rezervasyondan önce iptal edilmeleri gerekir.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r FROM Reservation r
            WHERE r.room.id IN (SELECT rm.id FROM Room rm WHERE rm.roomType.id = :roomTypeId)
              AND r.status = :pending AND r.holdExpiresAt <= :now
              AND r.stay.checkIn < :checkOut AND r.stay.checkOut > :checkIn
            """)
    List<Reservation> findExpiredHoldsForUpdate(@Param("roomTypeId") UUID roomTypeId,
                                                @Param("checkIn") LocalDate checkIn,
                                                @Param("checkOut") LocalDate checkOut, @Param("now") Instant now,
                                                @Param("pending") ReservationStatus pending);

    /** Zamanlanmış iş için: süresi dolan ödeme bekleyen rezervasyonlar, eskiden yeniye. */
    default List<Reservation> findExpiredHolds(Instant now, int limit) {
        return findByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAt(ReservationStatus.PENDING, now,
                Limit.of(limit));
    }

    List<Reservation> findByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAt(ReservationStatus status,
                                                                                     Instant now, Limit limit);
}
