package com.marun.hotel.service;

import com.marun.hotel.domain.common.BusinessTime;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationStatus;
import com.marun.hotel.persistence.NightlyOccupancy;
import com.marun.hotel.persistence.OccupancyQueries;
import com.marun.hotel.persistence.ReservationRepository;
import com.marun.hotel.persistence.RevenueQueries;
import com.marun.hotel.persistence.RevenueRow;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.DailyList;
import com.marun.hotel.service.Views.ReservationView;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Doluluk, gelir ve günlük liste raporları. */
@Service
@Transactional(readOnly = true)
public class ReportService {

    /** Bir gecenin doluluğu. */
    public record OccupancyNight(LocalDate night, long occupiedRooms, long sellableRooms, BigDecimal rate,
                                 int percent) {
    }

    /** Bir otelin bir aydaki geliri: tahsilatlar − iadeler. */
    public record RevenueLine(UUID hotelId, String hotelName, YearMonth month, BigDecimal charged,
                              BigDecimal refunded, BigDecimal net) {
    }

    static final int MAX_REPORT_DAYS = 366;

    private final OccupancyQueries occupancy;
    private final RevenueQueries revenue;
    private final ReservationRepository reservations;
    private final PaymentService payments;
    private final Loader load;
    private final AccessPolicy policy;
    private final Clock clock;

    public ReportService(OccupancyQueries occupancy, RevenueQueries revenue, ReservationRepository reservations,
                         PaymentService payments, Loader load, AccessPolicy policy, Clock clock) {
        this.occupancy = occupancy;
        this.revenue = revenue;
        this.reservations = reservations;
        this.payments = payments;
        this.load = load;
        this.policy = policy;
        this.clock = clock;
    }

    /** @param to hariç */
    public List<OccupancyNight> hotelOccupancy(CurrentUser actor, UUID hotelId, LocalDate from, LocalDate to) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_REPORT, Loader.target(hotel));
        return occupancy.forHotel(hotelId, period(from, to), clock.instant()).stream()
                .map(ReportService::night).toList();
    }

    /** @param to hariç */
    public List<OccupancyNight> chainOccupancy(CurrentUser actor, UUID chainId, LocalDate from, LocalDate to) {
        policy.require(actor, Permission.CHAIN_REPORT, Target.chain(load.chain(chainId).getId()));
        return occupancy.forChain(chainId, period(from, to), clock.instant()).stream()
                .map(ReportService::night).toList();
    }

    /** Ay aralığı, iki uç dahil. Ay, ödemenin Türkiye saatiyle yapıldığı aydır. */
    public List<RevenueLine> hotelRevenue(CurrentUser actor, UUID hotelId, YearMonth from, YearMonth to) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.HOTEL_REPORT, Loader.target(hotel));
        return lines(range(from, to), r -> revenue.forHotel(hotelId, r[0], r[1]));
    }

    public List<RevenueLine> chainRevenue(CurrentUser actor, UUID chainId, YearMonth from, YearMonth to) {
        policy.require(actor, Permission.CHAIN_REPORT, Target.chain(load.chain(chainId).getId()));
        return lines(range(from, to), r -> revenue.forChain(chainId, r[0], r[1]));
    }

    /** Resepsiyonun günlük listesi: gelecekler, ayrılacaklar ve oteldekiler. */
    public DailyList dailyList(CurrentUser actor, UUID hotelId, LocalDate date) {
        Hotel hotel = load.hotel(hotelId);
        policy.require(actor, Permission.FRONT_DESK, Loader.target(hotel));
        LocalDate day = date == null ? BusinessTime.today(clock) : date;
        return new DailyList(hotelId, day,
                views(reservations.findArrivals(hotelId,
                        ReservationStatus.CONFIRMED, day)),
                views(reservations.findDepartures(hotelId,
                        ReservationStatus.CHECKED_IN, day)),
                views(reservations.findByHotelIdAndStatusOrderByCode(hotelId, ReservationStatus.CHECKED_IN)));
    }

    private List<ReservationView> views(List<Reservation> list) {
        return list.stream().map(r -> Views.reservation(r, payments.netPaid(r))).toList();
    }

    private static StayPeriod period(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw DomainException.invalid("Başlangıç ve bitiş tarihi seçilmeli");
        }
        StayPeriod period = new StayPeriod(from, to);
        if (period.nights() > MAX_REPORT_DAYS) {
            throw DomainException.invalid("Rapor en fazla " + MAX_REPORT_DAYS + " gün olabilir");
        }
        return period;
    }

    private static Instant[] range(YearMonth from, YearMonth to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw DomainException.invalid("Geçerli bir ay aralığı seçilmeli");
        }
        if (from.plusMonths(24).isBefore(to)) {
            throw DomainException.invalid("Rapor en fazla 24 ay olabilir");
        }
        return new Instant[]{BusinessTime.at(from.atDay(1), LocalTime.MIDNIGHT),
                BusinessTime.at(to.plusMonths(1).atDay(1), LocalTime.MIDNIGHT)};
    }

    private static List<RevenueLine> lines(Instant[] range, Function<Instant[], List<RevenueRow>> query) {
        return query.apply(range).stream()
                .map(r -> new RevenueLine(r.hotelId(), r.hotelName(), r.month(), r.charged(), r.refunded(), r.net()))
                .toList();
    }

    private static OccupancyNight night(NightlyOccupancy n) {
        return new OccupancyNight(n.night(), n.occupiedRooms(), n.sellableRooms(), n.rate(), n.percent());
    }
}
