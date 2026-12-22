package com.marun.hotel.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import com.marun.hotel.domain.pricing.PricingRuleType;
import java.math.BigDecimal;
import java.time.Month;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class HotelModelTests {

    private final DomainFixtures f = new DomainFixtures();

    @Test
    void roomTakesHotelFromRoomTypeAndCannotMoveToAnotherHotelsType() {
        Hotel other = new Hotel(f.chain, "Lale Nilüfer", "Bursa", "Nilüfer", 4);
        RoomType otherType = new RoomType(other, "Standart", new BigDecimal("900"), 2);

        assertThat(f.room101.getHotel()).isEqualTo(f.hotel);
        assertThatThrownBy(() -> f.room101.changeType(otherType)).isInstanceOf(DomainException.class);
    }

    @Test
    void outOfServiceRoomIsNotSellable() {
        f.room101.putOutOfService();
        assertThat(f.room101.isSellable()).isFalse();

        f.room101.returnToService();
        assertThat(f.room101.isSellable()).isTrue();
    }

    @Test
    void rejectsInvalidHotelData() {
        assertThatThrownBy(() -> new Hotel(f.chain, " ", "İzmir", "Adres", 4)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Hotel(f.chain, "Otel", "İzmir", "Adres", 6)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new RoomType(f.hotel, "Tip", BigDecimal.ZERO, 2)).isInstanceOf(DomainException.class);
    }

    @Test
    void hotelStoresSearchKeyOfItsCity() {
        assertThat(f.hotel.getCityKey()).isEqualTo("istanbul");
    }

    @Test
    void hotelCityMustBeOneOfTheProvincesAndIsStoredWithItsOfficialName() {
        Hotel hotel = new Hotel(f.chain, "Otel", "  IZMIR ", "Adres", 4);
        assertThat(hotel.getCity()).isEqualTo("İzmir");

        hotel.relocate("sanliurfa", "Adres");
        assertThat(hotel.getCity()).isEqualTo("Şanlıurfa");

        assertThatThrownBy(() -> new Hotel(f.chain, "Otel", "Kadıköy", "Adres", 4))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("81 ilinden");
        assertThatThrownBy(() -> hotel.relocate("Atlantis", "Adres")).isInstanceOf(DomainException.class);
        assertThat(hotel.getCity()).isEqualTo("Şanlıurfa");
    }

    @Test
    void roomTypeCapacityIsAtMostSeven() {
        RoomType family = new RoomType(f.hotel, "Aile", new BigDecimal("3000"), 7);
        assertThat(family.getCapacity()).isEqualTo(RoomType.MAX_CAPACITY);

        assertThatThrownBy(() -> new RoomType(f.hotel, "Büyük", new BigDecimal("3000"), 8))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> family.changeCapacity(8)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> family.changeCapacity(0)).isInstanceOf(DomainException.class);
    }

    @Test
    void roleAssignmentsCarryOnlyTheirOwnScope() {
        UserAccount user = new UserAccount("mudur@example.com", "hash", "Mehmet Demir");

        RoleAssignment manager = RoleAssignment.hotelManager(user, f.hotel);
        RoleAssignment chainAdmin = RoleAssignment.chainAdmin(user, f.chain);

        assertThat(manager.getRole()).isEqualTo(Role.HOTEL_MANAGER);
        assertThat(manager.getHotel()).isEqualTo(f.hotel);
        assertThat(manager.getChain()).isNull();
        assertThat(chainAdmin.getHotel()).isNull();
        assertThat(Role.CUSTOMER.isStaff()).isFalse();
    }

    @Test
    void rejectsInvalidEmail() {
        assertThatThrownBy(() -> new UserAccount("ayse", "hash", "Ayşe")).isInstanceOf(DomainException.class);
    }

    @ParameterizedTest
    @CsvSource({
            "JUNE, AUGUST, JULY, true",
            "JUNE, AUGUST, SEPTEMBER, false",
            "DECEMBER, FEBRUARY, JANUARY, true",
            "DECEMBER, FEBRUARY, NOVEMBER, false"
    })
    void seasonMayWrapAroundYearEnd(Month start, Month end, Month month, boolean applies) {
        PricingRuleDefinition season = PricingRuleDefinition.season(f.chain, null, start, end, new BigDecimal("1.3"));

        assertThat(season.appliesInMonth(month)).isEqualTo(applies);
    }

    @Test
    void pricingRuleHotelMustBelongToChain() {
        HotelChain otherChain = new HotelChain("Martı Resort");

        assertThatThrownBy(() -> PricingRuleDefinition.threshold(otherChain, f.hotel, PricingRuleType.LONG_STAY, 7,
                new BigDecimal("0.92"))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PricingRuleDefinition.threshold(f.chain, null, PricingRuleType.OCCUPANCY, 101,
                new BigDecimal("1.25"))).isInstanceOf(DomainException.class);
    }
}
