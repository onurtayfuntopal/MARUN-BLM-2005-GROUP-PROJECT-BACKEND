package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.PaymentScenario;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.service.HotelService.HotelDetails;
import com.marun.hotel.service.ReservationService.NewReservation;
import com.marun.hotel.service.ReservationService.StayChange;
import com.marun.hotel.service.RoomService.RoomTypeDetails;
import com.marun.hotel.service.Views.GuestView;
import com.marun.hotel.service.Views.ReservationView;
import java.math.BigDecimal;
import java.time.Month;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

/**
 * Her servis metodu kapsam dışı kullanıcıyı reddeder: yanlış rol {@code FORBIDDEN}, doğru rol ama başka
 * zincir/otel {@code NOT_FOUND}. Reddedilen çağrı hiçbir şey değiştirmez. Kapsam dışı kullanıcılar: başka zincirin
 * yöneticisi, aynı zincirde başka otelin resepsiyonisti ve başka bir müşteri.
 */
class ServiceScopeTests extends BusinessTestBase {

    @Test
    void outOfScopeUsersAreRejectedEverywhere() {
        GuestView guest = walkInGuest("Kapsam");
        ReservationView reservation = reservationService.create(receptionist, new NewReservation(standard.id(),
                MARCH_10, MARCH_10.plusDays(2), 2, guest.id(), null, null));
        UUID ruleId = pricingRuleService.chainRules(chainAdmin, chain.id()).getFirst().id();
        UUID roomId = standardRooms.getFirst().id();
        UUID reservationId = reservation.id();
        HotelDetails details = new HotelDetails("X", "İzmir", "Konak", null, null, 3, null, null);
        RoomTypeDetails typeDetails = new RoomTypeDetails("X", null, BigDecimal.TEN, 1, null);
        YearMonth month = YearMonth.of(2027, 3);

        Map<String, Call> calls = new LinkedHashMap<>();
        calls.put("chain.create", u -> chainService.create(u, "Yasak " + UUID.randomUUID()));
        calls.put("chain.rename", u -> chainService.rename(u, chain.id(), "Yasak"));
        calls.put("chain.setActive", u -> chainService.setActive(u, chain.id(), false));
        calls.put("hotel.create", u -> hotelService.create(u, chain.id(), details));
        calls.put("hotel.update", u -> hotelService.update(u, hotel.id(), details));
        calls.put("hotel.setActive", u -> hotelService.setActive(u, hotel.id(), false));
        calls.put("room.createType", u -> roomService.createRoomType(u, hotel.id(), typeDetails));
        calls.put("room.updateType", u -> roomService.updateRoomType(u, standard.id(), typeDetails));
        calls.put("room.setTypeActive", u -> roomService.setRoomTypeActive(u, standard.id(), false));
        calls.put("room.create", u -> roomService.createRoom(u, standard.id(), "999", 9));
        calls.put("room.changeType", u -> roomService.changeRoomType(u, roomId, suite.id()));
        calls.put("room.outOfService", u -> roomService.putOutOfService(u, roomId));
        calls.put("room.returnToService", u -> roomService.returnToService(u, roomId));
        calls.put("room.list", u -> roomService.rooms(u, hotel.id()));
        calls.put("guest.create", u -> guestService.create(u, chain.id(), "X", "x@example.com", "1"));
        calls.put("guest.update", u -> guestService.update(u, guest.id(), "X", "x@example.com", "1"));
        calls.put("guest.search", u -> guestService.searchByEmail(u, chain.id(), "x@example.com"));
        calls.put("guest.link", u -> guestService.linkAccount(u, guest.id(), customer.id()));
        calls.put("pricing.chainRules", u -> pricingRuleService.chainRules(u, chain.id()));
        calls.put("pricing.hotelRules", u -> pricingRuleService.hotelRules(u, hotel.id()));
        calls.put("pricing.createSeason", u -> pricingRuleService.createSeason(u, chain.id(), hotel.id(),
                Month.MARCH, Month.MARCH, new BigDecimal("2")));
        calls.put("pricing.createThreshold", u -> pricingRuleService.createThreshold(u, chain.id(), null,
                PricingRuleType.LOYALTY, 1, new BigDecimal("0.5")));
        calls.put("pricing.changeMultiplier", u -> pricingRuleService.changeMultiplier(u, ruleId,
                new BigDecimal("5")));
        calls.put("pricing.setActive", u -> pricingRuleService.setActive(u, ruleId, false));
        calls.put("reservation.createForGuest", u -> reservationService.create(u, new NewReservation(standard.id(),
                MARCH_10, MARCH_10.plusDays(1), 1, guest.id(), null, null)));
        calls.put("reservation.get", u -> reservationService.get(u, reservationId));
        calls.put("reservation.getByCode", u -> reservationService.getByCode(u, reservation.code()));
        calls.put("reservation.guestHistory", u -> reservationService.guestHistory(u, guest.id(), Pageable.unpaged()));
        calls.put("reservation.forHotel", u -> reservationService.forHotel(u, hotel.id(), MARCH_10,
                MARCH_10.plusDays(1), Pageable.unpaged()));
        calls.put("reservation.change", u -> reservationService.change(u, reservationId, new StayChange(null,
                MARCH_10, MARCH_10.plusDays(1), 1, null, null, null)));
        calls.put("reservation.changeRoom", u -> reservationService.changeRoom(u, reservationId, roomId));
        calls.put("reservation.checkIn", u -> reservationService.checkIn(u, reservationId));
        calls.put("reservation.checkOut", u -> reservationService.checkOut(u, reservationId));
        calls.put("reservation.noShow", u -> reservationService.markNoShow(u, reservationId));
        calls.put("reservation.cancel", u -> reservationService.cancel(u, reservationId, null));
        calls.put("payment.pay", u -> paymentService.pay(u, reservationId, PaymentScenario.SUCCESS,
                UUID.randomUUID().toString()));
        calls.put("payment.list", u -> paymentService.payments(u, reservationId));
        calls.put("report.hotelOccupancy", u -> reportService.hotelOccupancy(u, hotel.id(), MARCH_10,
                MARCH_10.plusDays(1)));
        calls.put("report.chainOccupancy", u -> reportService.chainOccupancy(u, chain.id(), MARCH_10,
                MARCH_10.plusDays(1)));
        calls.put("report.hotelRevenue", u -> reportService.hotelRevenue(u, hotel.id(), month, month));
        calls.put("report.chainRevenue", u -> reportService.chainRevenue(u, chain.id(), month, month));
        calls.put("report.dailyList", u -> reportService.dailyList(u, hotel.id(), MARCH_10));

        // Misafir kayıtları zincire aittir: zincirdeki her otelin resepsiyonu misafir yönetir (GUEST_MANAGE, CHAIN).
        Set<String> chainWideGuestCalls = Set.of("guest.create", "guest.update", "guest.search", "guest.link",
                "reservation.guestHistory");
        for (CurrentUser outsider : new CurrentUser[]{otherChainAdmin, otherReceptionist, otherCustomer}) {
            calls.forEach((name, call) -> {
                if (outsider == otherReceptionist && chainWideGuestCalls.contains(name)) {
                    return;
                }
                Throwable thrown = catchThrowable(() -> call.run(outsider));
                assertThat(thrown).as(name + " / " + outsider.grants()).isInstanceOf(DomainException.class);
                assertThat(((DomainException) thrown).getCode()).as(name + " / " + outsider.grants())
                        .isIn(DomainException.NOT_FOUND, DomainException.FORBIDDEN);
            });
        }

        ReservationView unchanged = reservationService.get(receptionist, reservationId);
        assertThat(unchanged.status()).isEqualTo(reservation.status());
        assertThat(unchanged.checkOut()).isEqualTo(reservation.checkOut());
        assertThat(paymentService.payments(receptionist, reservationId)).isEmpty();
        assertThat(chainService.listActive()).extracting(Views.ChainView::id).contains(chain.id());
    }

    @Test
    void customerCannotBookForSomeoneElsesGuestRecord() {
        GuestView guest = walkInGuest("Başkası");

        assertCode(() -> reservationService.create(customer, new NewReservation(standard.id(), MARCH_10,
                MARCH_10.plusDays(1), 1, guest.id(), null, null)), DomainException.NOT_FOUND);
    }

    @Test
    void guestIsNeverLinkedAutomaticallyByEmail() {
        GuestView sameEmail = guestService.create(receptionist, chain.id(), "Aynı E-posta",
                customer.email(), "1");

        ReservationView reservation = reservationService.create(customer, new NewReservation(standard.id(),
                MARCH_10, MARCH_10.plusDays(1), 1, null, null, null));

        assertThat(reservation.guestId()).isNotEqualTo(sameEmail.id());
        GuestView linked = guestService.linkAccount(receptionist, sameEmail.id(), otherCustomer.id());
        assertThat(linked.userId()).isEqualTo(otherCustomer.id());
        assertCode(() -> guestService.linkAccount(receptionist, sameEmail.id(), customer.id()),
                DomainException.VALIDATION_FAILED);
    }

    @Test
    void overlappingSeasonsAreRejected() {
        assertCode(() -> pricingRuleService.createSeason(chainAdmin, chain.id(), null, Month.AUGUST,
                Month.SEPTEMBER, new BigDecimal("1.1")), DomainException.VALIDATION_FAILED);
        assertThat(pricingRuleService.createSeason(chainAdmin, chain.id(), null, Month.DECEMBER, Month.JANUARY,
                new BigDecimal("1.1")).active()).isTrue();
        assertCode(() -> pricingRuleService.createThreshold(chainAdmin, chain.id(), null,
                PricingRuleType.OCCUPANCY, 80, new BigDecimal("1.5")), DomainException.VALIDATION_FAILED);
        assertThat(pricingRuleService.chainRules(chainAdmin, chain.id())).hasSize(6);
    }

    @FunctionalInterface
    private interface Call {
        Object run(CurrentUser user);
    }
}
