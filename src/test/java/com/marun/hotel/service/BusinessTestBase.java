package com.marun.hotel.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestClock;
import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Grant;
import com.marun.hotel.service.HotelService.HotelDetails;
import com.marun.hotel.service.RoomService.RoomTypeDetails;
import com.marun.hotel.service.Views.ChainView;
import com.marun.hotel.service.Views.GuestView;
import com.marun.hotel.service.Views.HotelView;
import com.marun.hotel.service.Views.RoomTypeView;
import com.marun.hotel.service.Views.RoomView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * İş katmanı testleri için gerçek veritabanında bir zincir, bir otel, 5 standart oda (1000 TL) ve 1 suit
 * (3000 TL) kurar. Saat 1 Mart 2027 12:00 (Türkiye) olarak sabitlenir; Mart sezon dışıdır. Sınıflar transaction'lı
 * değildir (eşzamanlılık ve yeni transaction'da yeniden deneme gerçek commit ister); kayıtlar her testten sonra
 * silinir.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
abstract class BusinessTestBase {

    static final Instant START = Instant.parse("2027-03-01T09:00:00Z");
    /** Konaklamalar: 10 Mart giriş; otelin giriş saati 14:00 (11:00Z). */
    static final LocalDate MARCH_10 = LocalDate.of(2027, 3, 10);

    @Autowired TestClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository users;
    @Autowired ChainService chainService;
    @Autowired HotelService hotelService;
    @Autowired RoomService roomService;
    @Autowired GuestService guestService;
    @Autowired AvailabilityService availability;
    @Autowired ReservationService reservationService;
    @Autowired PaymentService paymentService;
    @Autowired ReportService reportService;
    @Autowired PricingRuleService pricingRuleService;

    CurrentUser superAdmin;
    CurrentUser chainAdmin;
    CurrentUser receptionist;
    CurrentUser customer;
    /** Başka zincirin yöneticisi ve başka otelin resepsiyonisti: kapsam dışı. */
    CurrentUser otherChainAdmin;
    CurrentUser otherReceptionist;
    CurrentUser otherCustomer;

    ChainView chain;
    HotelView hotel;
    RoomTypeView standard;
    RoomTypeView suite;
    List<RoomView> standardRooms = new ArrayList<>();
    RoomView suiteRoom;
    private final List<UUID> createdUsers = new ArrayList<>();

    @BeforeEach
    void createHotel() {
        clock.set(START);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        superAdmin = user("admin", Grant.superAdmin());
        chain = chainService.create(superAdmin, "Test Zinciri " + suffix);
        chainAdmin = user("zincir", Grant.chainAdmin(chain.id()));
        hotel = hotelService.create(chainAdmin, chain.id(),
                new HotelDetails("Test Otel " + suffix, "İzmir", "Konak", "0232 000 00 00", null, 4, null, null));
        receptionist = user("resepsiyon", Grant.receptionist(chain.id(), hotel.id()));
        customer = user("musteri", Grant.customer());
        otherCustomer = user("diger", Grant.customer());
        otherChainAdmin = new CurrentUser(UUID.randomUUID(), "x@test.example", false,
                List.of(Grant.chainAdmin(UUID.randomUUID())));
        otherReceptionist = new CurrentUser(UUID.randomUUID(), "y@test.example", false,
                List.of(Grant.receptionist(chain.id(), UUID.randomUUID())));

        standard = roomService.createRoomType(chainAdmin, hotel.id(),
                new RoomTypeDetails("Standart", null, new BigDecimal("1000"), 2, null));
        suite = roomService.createRoomType(chainAdmin, hotel.id(),
                new RoomTypeDetails("Suit", null, new BigDecimal("3000"), 4, null));
        for (int i = 1; i <= 5; i++) {
            standardRooms.add(roomService.createRoom(chainAdmin, standard.id(), "10" + i, 1));
        }
        suiteRoom = roomService.createRoom(chainAdmin, suite.id(), "301", 3);
    }

    @AfterEach
    void deleteHotel() {
        clock.reset();
        String reservations = "SELECT id FROM reservation WHERE hotel_id = ?";
        for (String table : List.of("payment", "reservation_night", "reservation_adjustment",
                "reservation_history")) {
            jdbc.update("DELETE FROM " + table + " WHERE reservation_id IN (" + reservations + ")", hotel.id());
        }
        jdbc.update("DELETE FROM reservation WHERE hotel_id = ?", hotel.id());
        jdbc.update("DELETE FROM guest WHERE chain_id = ?", chain.id());
        jdbc.update("DELETE FROM room WHERE hotel_id = ?", hotel.id());
        jdbc.update("DELETE FROM room_type WHERE hotel_id = ?", hotel.id());
        jdbc.update("DELETE FROM pricing_rule WHERE chain_id = ?", chain.id());
        jdbc.update("DELETE FROM hotel WHERE chain_id = ?", chain.id());
        jdbc.update("DELETE FROM hotel_chain WHERE id = ?", chain.id());
        createdUsers.forEach(id -> jdbc.update("DELETE FROM user_account WHERE id = ?", id));
    }

    /** Veritabanında hesabı olan kullanıcı (rezervasyon geçmişi kullanıcıya bağlanır). */
    CurrentUser user(String name, Grant grant) {
        String email = name + "-" + UUID.randomUUID() + "@test.example";
        UserAccount account = new UserAccount(email, "$2a$10$notarealhashnotarealhashnotarealhashnotarealhash12",
                name);
        account.changeProfile(name, "0555 000 00 00");
        users.save(account);
        createdUsers.add(account.getId());
        return new CurrentUser(account.getId(), email, false, List.of(grant));
    }

    GuestView walkInGuest(String name) {
        return guestService.create(receptionist, chain.id(), name, "misafir-" + UUID.randomUUID() + "@test.example",
                "0555 111 11 11");
    }

    static void assertCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode()).isEqualTo(code);
    }
}
