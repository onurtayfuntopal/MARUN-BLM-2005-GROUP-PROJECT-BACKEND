package com.marun.hotel.domain;

import static com.marun.hotel.domain.DomainFixtures.JUNE_10;
import static com.marun.hotel.domain.DomainFixtures.NOW;
import static com.marun.hotel.domain.DomainFixtures.STAFF;
import static com.marun.hotel.domain.DomainFixtures.discount;
import static com.marun.hotel.domain.DomainFixtures.flatNights;
import static com.marun.hotel.domain.DomainFixtures.nights;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationHistory;
import com.marun.hotel.domain.reservation.ReservationStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReservationTests {

    private static final StayPeriod STAY = nights(JUNE_10, 3);

    private final DomainFixtures f = new DomainFixtures();

    // --- Oluşturma ---

    @Test
    void startsPendingAndRecordsHistory() {
        Reservation reservation = f.pending(STAY);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(reservation.getHotel()).isEqualTo(f.hotel);
        assertThat(reservation.getHistory()).singleElement()
                .satisfies(h -> {
                    assertThat(h.getFromStatus()).isNull();
                    assertThat(h.getToStatus()).isEqualTo(ReservationStatus.PENDING);
                });
    }

    @Test
    void rejectsGuestOfAnotherChain() {
        Guest stranger = new Guest(new HotelChain("Martı Resort"), "Ali", "ali@example.com", "555");

        assertThatThrownBy(() -> new Reservation("R-1", f.standard, f.room101, stranger, STAY, 2,
                NOW.plusSeconds(900), STAFF, NOW)).isInstanceOf(DomainException.class).hasMessageContaining("zincir");
    }

    @Test
    void rejectsRoomOfAnotherHotel() {
        Hotel other = new Hotel(f.chain, "Lale Nilüfer", "Bursa", "Nilüfer", 4);
        Room otherRoom = new Room(new RoomType(other, "Standart", new BigDecimal("900"), 2), "101", 1);

        assertThatThrownBy(() -> new Reservation("R-1", f.standard, otherRoom, f.guest, STAY, 2,
                NOW.plusSeconds(900), STAFF, NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsMoreGuestsThanCapacityAndHoldInThePast() {
        assertThatThrownBy(() -> new Reservation("R-1", f.standard, f.room101, f.guest, STAY, 3,
                NOW.plusSeconds(900), STAFF, NOW)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Reservation("R-1", f.standard, f.room101, f.guest, STAY, 2,
                NOW, STAFF, NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void canSellAStandardBookingInAnUpgradedRoom() {
        Reservation reservation = new Reservation("R-1", f.standard, f.room301, f.guest, STAY, 2,
                NOW.plusSeconds(900), STAFF, NOW);

        assertThat(reservation.getRoomType()).isEqualTo(f.standard);
        assertThat(reservation.getRoom()).isEqualTo(f.room301);
    }

    // --- Fiyat ---

    @Test
    void computesTotalsFromNightsAndAdjustments() {
        Reservation reservation = f.pending(STAY);

        reservation.applyPricing(flatNights(STAY), List.of(discount(PricingRuleType.EARLY_BOOKING, "-300")));

        assertThat(reservation.getSubtotal()).isEqualByComparingTo("3000");
        assertThat(reservation.getTotalPrice()).isEqualByComparingTo("2700");
        assertThat(reservation.getTotalPrice().scale()).isEqualTo(2);
    }

    @Test
    void pricingMustCoverEveryNightExactlyOnce() {
        Reservation reservation = f.pending(STAY);

        assertThatThrownBy(() -> reservation.applyPricing(flatNights(nights(JUNE_10, 2)), List.of()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> reservation.applyPricing(flatNights(STAY),
                List.of(discount(PricingRuleType.LOYALTY, "-10"), discount(PricingRuleType.LOYALTY, "-10"))))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> discount(PricingRuleType.SEASON, "-10")).isInstanceOf(DomainException.class);
    }

    // --- Durum geçişleri (FR-06) ---

    @Test
    void goesThroughTheWholeLifecycle() {
        Reservation reservation = f.confirmed(STAY);
        reservation.checkIn(JUNE_10, STAFF, NOW.plus(Duration.ofDays(9)));
        reservation.checkOut(STAFF, NOW.plus(Duration.ofDays(12)));

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CHECKED_OUT);
        assertThat(reservation.getHoldExpiresAt()).isNull();
        assertThat(reservation.getActualCheckInAt()).isNotNull();
        assertThat(reservation.getActualCheckOutAt()).isNotNull();
        assertThat(reservation.getHistory()).extracting(ReservationHistory::getToStatus).containsExactly(
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN,
                ReservationStatus.CHECKED_OUT);
    }

    @Test
    void cannotConfirmWithoutPriceOrAfterHoldExpires() {
        Reservation unpriced = f.pending(STAY);
        assertThatThrownBy(() -> unpriced.confirm(STAFF, NOW)).isInstanceOf(DomainException.class);

        Reservation late = f.pending(STAY);
        late.applyPricing(flatNights(STAY), List.of());
        assertThatThrownBy(() -> late.confirm(STAFF, NOW.plus(Duration.ofMinutes(15))))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.HOLD_EXPIRED);
    }

    @Test
    void expiresHoldOnlyAfterDeadline() {
        Reservation reservation = f.pending(STAY);
        assertThatThrownBy(() -> reservation.expireHold(NOW.plusSeconds(60))).isInstanceOf(DomainException.class);

        Instant deadline = NOW.plus(Duration.ofMinutes(15));
        reservation.expireHold(deadline);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(reservation.getCancelledAt()).isEqualTo(deadline);
        assertThat(reservation.getHistory().getLast().getChangedBy()).as("sistem işlemi").isNull();
    }

    @Test
    void cancelsOnlyBeforeCheckIn() {
        Reservation pending = f.pending(STAY);
        pending.cancel(STAFF, NOW, "Müşteri vazgeçti");
        assertThat(pending.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(pending.getHistory().getLast().getNote()).isEqualTo("Müşteri vazgeçti");

        Reservation checkedIn = f.confirmed(STAY);
        checkedIn.checkIn(JUNE_10, STAFF, NOW);
        assertThatThrownBy(() -> checkedIn.cancel(STAFF, NOW, null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(DomainException.INVALID_STATUS);
        assertThatThrownBy(() -> pending.cancel(STAFF, NOW, null)).isInstanceOf(DomainException.class);
    }

    @Test
    void checksInOnlyDuringTheStay() {
        Reservation reservation = f.confirmed(STAY);

        assertThatThrownBy(() -> reservation.checkIn(JUNE_10.minusDays(1), STAFF, NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> reservation.checkIn(STAY.checkOut(), STAFF, NOW))
                .isInstanceOf(DomainException.class);

        reservation.checkIn(JUNE_10.plusDays(1), STAFF, NOW);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CHECKED_IN);
    }

    @Test
    void cannotCheckInWhenRoomIsOutOfService() {
        Reservation reservation = f.confirmed(STAY);
        f.room101.putOutOfService();

        assertThatThrownBy(() -> reservation.checkIn(JUNE_10, STAFF, NOW)).isInstanceOf(DomainException.class);
    }

    @Test
    void marksNoShowOnlyAfterCheckInDay() {
        Reservation reservation = f.confirmed(STAY);
        assertThatThrownBy(() -> reservation.markNoShow(JUNE_10, STAFF, NOW)).isInstanceOf(DomainException.class);

        reservation.markNoShow(JUNE_10.plusDays(1), STAFF, NOW);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.NO_SHOW);
        assertThat(reservation.getStatus().isClosed()).isTrue();
    }

    @Test
    void checkOutRequiresCheckIn() {
        assertThatThrownBy(() -> f.confirmed(STAY).checkOut(STAFF, NOW)).isInstanceOf(DomainException.class);
    }

    // --- Oda değişikliği ---

    @Test
    void changesRoomWithinHotelAndRecordsIt() {
        Reservation reservation = f.confirmed(STAY);

        reservation.changeRoom(f.room301, STAFF, NOW);

        assertThat(reservation.getRoom()).isEqualTo(f.room301);
        assertThat(reservation.getRoomType()).as("satılan tip değişmez").isEqualTo(f.standard);
        assertThat(reservation.getHistory().getLast().getNote()).contains("101").contains("301");
    }

    @Test
    void newRoomMustFitTheGuests() {
        Reservation reservation = new Reservation("R-1", f.suite, f.room301, f.guest, STAY, 4,
                NOW.plusSeconds(900), STAFF, NOW);

        assertThatThrownBy(() -> reservation.changeRoom(f.room101, STAFF, NOW)).isInstanceOf(DomainException.class);
    }
}
