package com.marun.hotel.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Gelir raporu: başarılı tahsilatlar ve iadeler, otel ve ay bazında. */
@Repository
public class RevenueQueries {

    private static final String QUERY = """
            SELECT h.id AS hotel_id, h.name AS hotel_name,
                   to_char(p.created_at AT TIME ZONE 'Europe/Istanbul', 'YYYY-MM') AS month,
                   coalesce(sum(p.amount) FILTER (WHERE p.type = 'CHARGE'), 0) AS charged,
                   coalesce(sum(p.amount) FILTER (WHERE p.type = 'REFUND'), 0) AS refunded
            FROM payment p
            JOIN reservation r ON r.id = p.reservation_id
            JOIN hotel h ON h.id = r.hotel_id
            WHERE p.status = 'SUCCEEDED' AND %s
              AND p.created_at >= :from AND p.created_at < :to
            GROUP BY h.id, h.name, month
            ORDER BY h.name, month
            """;

    private final JdbcClient jdbc;

    public RevenueQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<RevenueRow> forHotel(UUID hotelId, Instant from, Instant to) {
        return run("h.id = :scopeId", hotelId, from, to);
    }

    public List<RevenueRow> forChain(UUID chainId, Instant from, Instant to) {
        return run("h.chain_id = :scopeId", chainId, from, to);
    }

    private List<RevenueRow> run(String scope, UUID scopeId, Instant from, Instant to) {
        return jdbc.sql(QUERY.formatted(scope))
                .param("scopeId", scopeId)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query((rs, row) -> new RevenueRow(rs.getObject("hotel_id", UUID.class), rs.getString("hotel_name"),
                        YearMonth.parse(rs.getString("month")), rs.getBigDecimal("charged"),
                        rs.getBigDecimal("refunded")))
                .list();
    }
}
