package com.marun.hotel.persistence;

import com.marun.hotel.domain.common.StayPeriod;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Gece gece doluluk (FR-05). Tarih serisi ürettiği için JPA yerine doğrudan SQL ile yazılır.
 *
 * <p>Dolu sayılan: süresi dolmamış {@code PENDING}, {@code CONFIRMED}, {@code CHECKED_IN} ve gerçek çıkış gününden
 * önceki geceler için {@code CHECKED_OUT}. Erken çıkışta kalan geceler boş sayılır. Yalnızca satışa açık
 * ({@code ACTIVE}) odalar hesaba katılır.
 */
@Repository
public class OccupancyQueries {

    private static final String QUERY = """
            WITH nights AS (
                SELECT d::date AS night
                FROM generate_series(CAST(:from AS date), CAST(:to AS date) - 1, interval '1 day') AS d
            ),
            rooms AS (
                SELECT r.id
                FROM room r JOIN hotel h ON h.id = r.hotel_id
                WHERE r.status = 'ACTIVE' AND h.status = 'ACTIVE' AND %s
            )
            SELECT n.night,
                   (SELECT count(DISTINCT res.room_id)
                    FROM reservation res
                    WHERE res.room_id IN (SELECT id FROM rooms)
                      AND res.id <> :exclude
                      AND res.check_in_date <= n.night AND res.check_out_date > n.night
                      AND (res.status IN ('CONFIRMED', 'CHECKED_IN')
                           OR (res.status = 'PENDING' AND res.hold_expires_at > :now)
                           OR (res.status = 'CHECKED_OUT'
                               AND n.night < (res.actual_check_out_at AT TIME ZONE 'Europe/Istanbul')::date))
                   ) AS occupied,
                   (SELECT count(*) FROM rooms) AS sellable
            FROM nights n
            ORDER BY n.night
            """;

    private static final UUID NO_RESERVATION = new UUID(0, 0);

    private final JdbcClient jdbc;

    public OccupancyQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<NightlyOccupancy> forHotel(UUID hotelId, StayPeriod period, Instant now) {
        return run("h.id = :scopeId", hotelId, period, now, NO_RESERVATION);
    }

    /** Fiyat hesabı için: yapılmakta veya değiştirilmekte olan rezervasyon doluluğa katılmaz. */
    public List<NightlyOccupancy> forHotelExcluding(UUID hotelId, StayPeriod period, Instant now, UUID reservationId) {
        return run("h.id = :scopeId", hotelId, period, now, reservationId);
    }

    public List<NightlyOccupancy> forChain(UUID chainId, StayPeriod period, Instant now) {
        return run("h.chain_id = :scopeId", chainId, period, now, NO_RESERVATION);
    }

    private List<NightlyOccupancy> run(String scope, UUID scopeId, StayPeriod period, Instant now, UUID exclude) {
        return jdbc.sql(QUERY.formatted(scope))
                .param("scopeId", scopeId)
                .param("from", period.checkIn())
                .param("to", period.checkOut())
                .param("now", Timestamp.from(now))
                .param("exclude", exclude == null ? NO_RESERVATION : exclude)
                .query((rs, row) -> new NightlyOccupancy(rs.getObject("night", java.time.LocalDate.class),
                        rs.getLong("occupied"), rs.getLong("sellable")))
                .list();
    }
}
