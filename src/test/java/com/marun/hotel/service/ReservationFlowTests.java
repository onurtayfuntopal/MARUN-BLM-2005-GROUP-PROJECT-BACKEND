package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.pricing.PriceQuote;
import com.marun.hotel.domain.reservation.PaymentScenario;
import com.marun.hotel.domain.reservation.PaymentStatus;
import com.marun.hotel.domain.reservation.PaymentType;
import com.marun.hotel.domain.reservation.ReservationStatus;
import com.marun.hotel.service.AvailabilityService.Offer;
import com.marun.hotel.service.PaymentService.PaymentResult;
import com.marun.hotel.service.ReservationService.NewReservation;
import com.marun.hotel.service.ReservationService.StayChange;
import com.marun.hotel.service.Views.CancellationResult;
import com.marun.hotel.service.Views.DailyList;
import com.marun.hotel.service.Views.GuestView;
import com.marun.hotel.service.Views.PaymentView;
import com.marun.hotel.service.Views.ReservationView;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

/** docs/phases/05-business.md, "Bitti sayılır" maddeleri. */
class ReservationFlowTests extends BusinessTestBase {

    private ReservationView reserveStandard(CurrentUserKind who, LocalDate checkIn, int nights) {
        return reservationService.create(who == CurrentUserKind.CUSTOMER ? customer : receptionist,
                new NewReservation(standard.id(), checkIn, checkIn.plusDays(nights), 2,
                        who == CurrentUserKind.CUSTOMER ? null : walkInGuest("Misafir").id(), null, null));
    }

    private ReservationView paid(ReservationView reservation) {
        return paymentService.pay(receptionist, reservation.id(), PaymentScenario.SUCCESS,
                UUID.randomUUID().toString()).reservation();
    }

    private enum CurrentUserKind { CUSTOMER, STAFF }

    @Test
    void searchReservePayCheckInAndCheckOut() {
        List<Offer> offers = availability.searchCity(customer, "izmir", MARCH_10, MARCH_10.plusDays(2), 2);
        Offer offer = offers.stream().filter(o -> o.roomType().id().equals(standard.id())).findFirst().orElseThrow();
        assertThat(offer.freeRooms()).isEqualTo(5);
        assertThat(offer.quote().total()).isEqualByComparingTo("2000.00");

        ReservationView reservation = reservationService.create(customer, new NewReservation(standard.id(), MARCH_10,
                MARCH_10.plusDays(2), 2, null, null, offer.quote().total()));
        assertThat(reservation.status()).isEqualTo(ReservationStatus.PENDING);
        assertThat(reservation.holdExpiresAt()).isEqualTo(START.plus(ReservationService.HOLD));
        assertThat(reservation.total()).isEqualByComparingTo("2000.00");
        assertThat(availability.searchHotel(null, hotel.id(), MARCH_10, MARCH_10.plusDays(2), 2))
                .filteredOn(o -> o.roomType().id().equals(standard.id()))
                .extracting(Offer::freeRooms).containsExactly(4L);

        clock.advance(Duration.ofMinutes(5));
        PaymentResult payment = paymentService.pay(customer, reservation.id(), PaymentScenario.SUCCESS, "pay-1");
        assertThat(payment.reservation().status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(payment.reservation().paid()).isEqualByComparingTo("2000.00");
        assertThat(payment.reservation().holdExpiresAt()).isNull();

        clock.set(Instant.parse("2027-03-10T12:00:00Z"));
        DailyList arrivals = reportService.dailyList(receptionist, hotel.id(), MARCH_10);
        assertThat(arrivals.arrivals()).extracting(ReservationView::id).containsExactly(reservation.id());
        ReservationView checkedIn = reservationService.checkIn(receptionist, reservation.id());
        assertThat(checkedIn.status()).isEqualTo(ReservationStatus.CHECKED_IN);
        assertThat(reportService.dailyList(receptionist, hotel.id(), MARCH_10).inHouse()).hasSize(1);

        clock.set(Instant.parse("2027-03-12T08:30:00Z"));
        assertThat(reportService.dailyList(receptionist, hotel.id(), MARCH_10.plusDays(2)).departures()).hasSize(1);
        ReservationView checkedOut = reservationService.checkOut(receptionist, reservation.id());
        assertThat(checkedOut.status()).isEqualTo(ReservationStatus.CHECKED_OUT);
        assertThat(checkedOut.history()).extracting(Views.HistoryEntry::to).containsExactly(
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED, ReservationStatus.CHECKED_IN,
                ReservationStatus.CHECKED_OUT);

        assertThat(reservationService.mine(customer, Pageable.unpaged()).getContent())
                .extracting(ReservationView::id).containsExactly(reservation.id());
        // Ödeme zamanı veritabanının saatidir; gelir o ayda görünür.
        YearMonth month = YearMonth.now(ZoneId.of("Europe/Istanbul"));
        assertThat(reportService.hotelRevenue(chainAdmin, hotel.id(), month, month))
                .singleElement().satisfies(line -> {
                    assertThat(line.charged()).isEqualByComparingTo("2000.00");
                    assertThat(line.net()).isEqualByComparingTo("2000.00");
                });
        assertThat(reportService.hotelOccupancy(chainAdmin, hotel.id(), MARCH_10, MARCH_10.plusDays(2)))
                .allSatisfy(night -> assertThat(night.sellableRooms()).isEqualTo(6));
    }

    @Test
    void changedPriceIsRejected() {
        assertCode(() -> reservationService.create(customer, new NewReservation(standard.id(), MARCH_10,
                MARCH_10.plusDays(2), 2, null, null, new BigDecimal("1999.99"))), DomainException.PRICE_CHANGED);
    }

    @Test
    void stayLimitsAreEnforced() {
        LocalDate today = LocalDate.of(2027, 3, 1);
        GuestView guest = walkInGuest("Sınır");
        assertCode(() -> reservationService.create(receptionist, new NewReservation(standard.id(),
                today.minusDays(1), today.plusDays(1), 1, guest.id(), null, null)), DomainException.VALIDATION_FAILED);
        assertCode(() -> reservationService.create(receptionist, new NewReservation(standard.id(),
                today, today.plusDays(31), 1, guest.id(), null, null)), DomainException.VALIDATION_FAILED);
        assertCode(() -> reservationService.create(receptionist, new NewReservation(standard.id(),
                today.plusDays(366), today.plusDays(367), 1, guest.id(), null, null)),
                DomainException.VALIDATION_FAILED);
        assertThat(reservationService.create(receptionist, new NewReservation(standard.id(), today,
                today.plusDays(30), 1, guest.id(), null, null)).status()).isEqualTo(ReservationStatus.PENDING);
    }

    @Test
    void onlyOneOfTwentyConcurrentRequestsGetsTheLastRoom() throws Exception {
        List<UUID> guests = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            guests.add(walkInGuest("Yarışan " + i).id());
        }
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<String>> requests = guests.stream().<Callable<String>>map(guestId -> () -> {
            start.await();
            try {
                reservationService.create(receptionist, new NewReservation(suite.id(), MARCH_10,
                        MARCH_10.plusDays(2), 2, guestId, null, null));
                return "OK";
            } catch (DomainException e) {
                return e.getCode();
            }
        }).toList();

        List<String> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(20)) {
            List<Future<String>> futures = requests.stream().map(pool::submit).toList();
            start.countDown();
            for (Future<String> future : futures) {
                results.add(future.get());
            }
        }

        assertThat(results).filteredOn("OK"::equals).hasSize(1);
        assertThat(results).filteredOn(DomainException.NO_ROOM_AVAILABLE::equals).hasSize(19);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reservation WHERE room_id = ?", Long.class,
                suiteRoom.id())).isEqualTo(1);
    }

    @Test
    void sameIdempotencyKeyChargesOnce() throws Exception {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<PaymentResult> pay = () -> {
            start.await();
            return paymentService.pay(customer, reservation.id(), PaymentScenario.SUCCESS, "same-key");
        };

        PaymentResult first;
        PaymentResult second;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<PaymentResult> a = pool.submit(pay);
            Future<PaymentResult> b = pool.submit(pay);
            start.countDown();
            first = a.get();
            second = b.get();
        }

        assertThat(first.payment().id()).isEqualTo(second.payment().id());
        assertThat(paymentService.payments(customer, reservation.id())).hasSize(1);
        assertThat(reservationService.get(customer, reservation.id()).paid()).isEqualByComparingTo("2000.00");
    }

    @Test
    void declinedPaymentIsRecordedAndReservationStaysPending() {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);

        assertCode(() -> paymentService.pay(customer, reservation.id(), PaymentScenario.DECLINED, "declined"),
                DomainException.PAYMENT_DECLINED);
        // Aynı anahtar ilk sonucu döner.
        assertCode(() -> paymentService.pay(customer, reservation.id(), PaymentScenario.SUCCESS, "declined"),
                DomainException.PAYMENT_DECLINED);

        assertThat(paymentService.payments(customer, reservation.id())).singleElement()
                .extracting(PaymentView::status).isEqualTo(PaymentStatus.DECLINED);
        assertThat(reservationService.get(customer, reservation.id()).status()).isEqualTo(ReservationStatus.PENDING);
        assertThat(paymentService.pay(customer, reservation.id(), PaymentScenario.SUCCESS, "retry")
                .reservation().status()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void expiredReservationCannotBePaidAndItsRoomIsResold() {
        ReservationView first = reservationService.create(receptionist, new NewReservation(suite.id(), MARCH_10,
                MARCH_10.plusDays(2), 2, walkInGuest("Geç kalan").id(), null, null));
        clock.advance(ReservationService.HOLD);

        ReservationView second = reservationService.create(receptionist, new NewReservation(suite.id(), MARCH_10,
                MARCH_10.plusDays(2), 2, walkInGuest("Sonraki").id(), null, null));

        assertThat(second.roomId()).isEqualTo(suiteRoom.id());
        assertThat(reservationService.get(receptionist, first.id()).status()).isEqualTo(ReservationStatus.CANCELLED);
        assertCode(() -> paymentService.pay(receptionist, first.id(), PaymentScenario.SUCCESS, "late"),
                DomainException.INVALID_STATUS);
        assertThat(paymentService.payments(receptionist, first.id())).isEmpty();
    }

    @Test
    void paymentAfterHoldExpiryCancelsTheReservation() {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);
        clock.advance(ReservationService.HOLD.minusSeconds(1));
        ReservationView other = reserveStandard(CurrentUserKind.STAFF, MARCH_10, 2);
        clock.advance(Duration.ofSeconds(1));

        assertCode(() -> paymentService.pay(customer, reservation.id(), PaymentScenario.SUCCESS, "too-late"),
                DomainException.HOLD_EXPIRED);
        assertThat(reservationService.get(customer, reservation.id()).status())
                .isEqualTo(ReservationStatus.CANCELLED);

        // Zamanlanmış iş diğerini iptal eder.
        clock.advance(ReservationService.HOLD);
        assertThat(reservationService.expireDueHolds()).isGreaterThanOrEqualTo(1);
        assertThat(reservationService.get(receptionist, other.id()).status()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    void pendingReservationIsCancelledForFree() {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);

        CancellationResult result = reservationService.cancel(customer, reservation.id(), "Planlar değişti");

        assertThat(result.reservation().status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(result.fee()).isZero();
        assertThat(result.refund()).isZero();
    }

    @Test
    void cancellingExactly48HoursBeforeCheckInRefundsEverything() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2));
        // Otelin giriş saati 14:00 (Türkiye) = 11:00Z
        clock.set(Instant.parse("2027-03-08T11:00:00Z"));

        CancellationResult result = reservationService.cancel(customer, reservation.id(), null);

        assertThat(result.fee()).isZero();
        assertThat(result.refund()).isEqualByComparingTo("2000.00");
        assertThat(result.reservation().paid()).isZero();
        assertThat(paymentService.payments(customer, reservation.id())).extracting(PaymentView::type)
                .containsExactly(PaymentType.CHARGE, PaymentType.REFUND);
    }

    @Test
    void cancellingLessThan48HoursBeforeCheckInChargesTheFirstNight() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2));
        clock.set(Instant.parse("2027-03-08T11:00:01Z"));

        CancellationResult result = reservationService.cancel(customer, reservation.id(), null);

        assertThat(result.fee()).isEqualByComparingTo("1000.00");
        assertThat(result.refund()).isEqualByComparingTo("1000.00");
        assertThat(result.reservation().paid()).isEqualByComparingTo("1000.00");
    }

    @Test
    void noShowChargesTheFirstNight() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.STAFF, MARCH_10, 3));
        clock.set(Instant.parse("2027-03-10T20:00:00Z"));
        assertCode(() -> reservationService.markNoShow(receptionist, reservation.id()),
                DomainException.INVALID_STATUS);

        clock.set(Instant.parse("2027-03-11T08:00:00Z"));
        CancellationResult result = reservationService.markNoShow(receptionist, reservation.id());

        assertThat(result.reservation().status()).isEqualTo(ReservationStatus.NO_SHOW);
        assertThat(result.fee()).isEqualByComparingTo("1000.00");
        assertThat(result.refund()).isEqualByComparingTo("2000.00");
    }

    @Test
    void confirmedReservationChangeChargesOrRefundsTheDifference() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2));

        ReservationView longer = reservationService.change(customer, reservation.id(), new StayChange(null,
                MARCH_10, MARCH_10.plusDays(3), 2, new BigDecimal("3000.00"), PaymentScenario.SUCCESS, "diff-1"));
        assertThat(longer.total()).isEqualByComparingTo("3000.00");
        assertThat(longer.paid()).isEqualByComparingTo("3000.00");
        assertThat(longer.nights()).hasSize(3);

        ReservationView upgraded = reservationService.change(customer, reservation.id(), new StayChange(suite.id(),
                MARCH_10, MARCH_10.plusDays(1), 2, null, null, null));
        assertThat(upgraded.roomId()).isEqualTo(suiteRoom.id());
        assertThat(upgraded.total()).isEqualByComparingTo("3000.00");
        assertThat(upgraded.paid()).isEqualByComparingTo("3000.00");

        ReservationView shorter = reservationService.change(customer, reservation.id(), new StayChange(standard.id(),
                MARCH_10, MARCH_10.plusDays(1), 2, null, null, null));
        assertThat(shorter.total()).isEqualByComparingTo("1000.00");
        assertThat(shorter.paid()).isEqualByComparingTo("1000.00");
        assertThat(shorter.status()).isEqualTo(ReservationStatus.CONFIRMED);

        clock.set(Instant.parse("2027-03-08T11:00:01Z"));
        assertCode(() -> reservationService.change(customer, reservation.id(), new StayChange(null, MARCH_10,
                MARCH_10.plusDays(2), 2, null, PaymentScenario.SUCCESS, "diff-2")), DomainException.INVALID_STATUS);
    }

    @Test
    void declinedDifferenceLeavesTheReservationUnchanged() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2));

        assertCode(() -> reservationService.change(customer, reservation.id(), new StayChange(null, MARCH_10,
                MARCH_10.plusDays(4), 2, null, PaymentScenario.DECLINED, "diff-declined")),
                DomainException.PAYMENT_DECLINED);

        ReservationView unchanged = reservationService.get(customer, reservation.id());
        assertThat(unchanged.checkOut()).isEqualTo(MARCH_10.plusDays(2));
        assertThat(unchanged.total()).isEqualByComparingTo("2000.00");
    }

    @Test
    void pendingChangeDoesNotExtendTheHold() {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);
        clock.advance(Duration.ofMinutes(10));

        ReservationView changed = reservationService.change(customer, reservation.id(), new StayChange(null,
                MARCH_10.plusDays(1), MARCH_10.plusDays(2), 2, null, null, null));

        assertThat(changed.holdExpiresAt()).isEqualTo(reservation.holdExpiresAt());
        assertThat(changed.total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void staffMovesGuestToAnotherRoomWithoutRepricing() {
        ReservationView reservation = paid(reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2));
        UUID target = standardRooms.stream().map(r -> r.id()).filter(id -> !id.equals(reservation.roomId()))
                .findFirst().orElseThrow();

        ReservationView moved = reservationService.changeRoom(receptionist, reservation.id(), target);

        assertThat(moved.roomId()).isEqualTo(target);
        assertThat(moved.total()).isEqualByComparingTo("2000.00");
        assertCode(() -> reservationService.changeRoom(customer, reservation.id(), reservation.roomId()),
                DomainException.FORBIDDEN);
    }

    @Test
    void roomWithUpcomingReservationCannotGoOutOfService() {
        ReservationView reservation = reservationService.create(receptionist, new NewReservation(suite.id(),
                MARCH_10, MARCH_10.plusDays(2), 2, walkInGuest("Bakım").id(), null, null));

        assertCode(() -> roomService.putOutOfService(receptionist, suiteRoom.id()), DomainException.INVALID_STATUS);

        reservationService.cancel(receptionist, reservation.id(), null);
        assertThat(roomService.putOutOfService(receptionist, suiteRoom.id()).status().name())
                .isEqualTo("OUT_OF_SERVICE");
        assertCode(() -> reservationService.create(receptionist, new NewReservation(suite.id(), MARCH_10,
                MARCH_10.plusDays(2), 2, walkInGuest("Yok").id(), null, null)), DomainException.NO_ROOM_AVAILABLE);
    }

    @Test
    void occupancySurchargeCountsOtherReservationsOnly() {
        // 6 odalı otelde 4 dolu: %66; 5 dolu: %83 → %80 eşiği geçilir.
        List<ReservationView> booked = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            booked.add(reserveStandard(CurrentUserKind.STAFF, MARCH_10, 1));
        }
        PriceQuote atFour = availability.quote(null, standard.id(), MARCH_10, MARCH_10.plusDays(1), 1);
        assertThat(atFour.total()).isEqualByComparingTo("1000.00");

        ReservationView fifth = reserveStandard(CurrentUserKind.STAFF, MARCH_10, 1);
        assertThat(fifth.total()).isEqualByComparingTo("1000.00");

        PriceQuote atFive = availability.quote(null, standard.id(), MARCH_10, MARCH_10.plusDays(1), 1);
        assertThat(atFive.total()).isEqualByComparingTo("1250.00");
        assertThat(atFive.nights().getFirst().occupancyMultiplier()).isEqualByComparingTo("1.25");

        // Değişiklikte rezervasyonun kendisi sayılmaz: 4/6.
        ReservationView repriced = reservationService.change(receptionist, fifth.id(), new StayChange(null,
                MARCH_10, MARCH_10.plusDays(1), 2, null, null, null));
        assertThat(repriced.total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void loyaltyDiscountAppliesAfterThreeCompletedStays() {
        LocalDate checkIn = MARCH_10;
        for (int i = 0; i < 3; i++) {
            clock.set(START);
            ReservationView stay = paid(reservationService.create(customer, new NewReservation(standard.id(),
                    checkIn, checkIn.plusDays(1), 1, null, null, null)));
            clock.set(checkIn.atTime(12, 0).atZone(ZoneId.of("Europe/Istanbul")).toInstant());
            reservationService.checkIn(receptionist, stay.id());
            reservationService.checkOut(receptionist, stay.id());
            checkIn = checkIn.plusDays(1);
        }
        clock.set(START);

        PriceQuote quote = availability.quote(customer, standard.id(), LocalDate.of(2027, 3, 20),
                LocalDate.of(2027, 3, 21), 1);
        PriceQuote anonymous = availability.quote(null, standard.id(), LocalDate.of(2027, 3, 20),
                LocalDate.of(2027, 3, 21), 1);

        assertThat(quote.total()).isEqualByComparingTo("950.00");
        assertThat(anonymous.total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void customerSeesOnlyOwnReservations() {
        ReservationView reservation = reserveStandard(CurrentUserKind.CUSTOMER, MARCH_10, 2);

        assertCode(() -> reservationService.get(otherCustomer, reservation.id()), DomainException.NOT_FOUND);
        assertCode(() -> paymentService.pay(otherCustomer, reservation.id(), PaymentScenario.SUCCESS, "steal"),
                DomainException.NOT_FOUND);
        assertCode(() -> reservationService.cancel(otherCustomer, reservation.id(), null), DomainException.NOT_FOUND);
        assertThat(reservationService.mine(otherCustomer, Pageable.unpaged())).isEmpty();
    }
}
