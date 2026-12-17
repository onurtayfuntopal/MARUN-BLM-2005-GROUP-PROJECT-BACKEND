package com.marun.hotel.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.common.StayPeriod;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.Hotel;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.hotel.Room;
import com.marun.hotel.domain.hotel.RoomType;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.domain.pricing.PricingRuleDefinition;
import com.marun.hotel.domain.pricing.PricingRuleType;
import com.marun.hotel.domain.reservation.Payment;
import com.marun.hotel.domain.reservation.PaymentStatus;
import com.marun.hotel.domain.reservation.PaymentType;
import com.marun.hotel.domain.reservation.Reservation;
import com.marun.hotel.domain.reservation.ReservationAdjustment;
import com.marun.hotel.domain.reservation.ReservationHistory;
import com.marun.hotel.domain.reservation.ReservationNight;
import com.marun.hotel.domain.reservation.ReservationStatus;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/** Entity eşleşmelerini ve repository sorgularını gerçek PostgreSQL üzerinde doğrular. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class PersistenceTests {

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private static final Instant NOW = Instant.parse("2027-06-01T09:00:00Z");
    private static final LocalDate JUNE_10 = LocalDate.of(2027, 6, 10);
    private static final StayPeriod STAY = new StayPeriod(JUNE_10, JUNE_10.plusDays(3));

    @Autowired private EntityManager em;
    @Autowired private HotelChainRepository chains;
    @Autowired private HotelRepository hotels;
    @Autowired private RoomTypeRepository roomTypes;
    @Autowired private RoomRepository rooms;
    @Autowired private AmenityRepository amenities;
    @Autowired private UserAccountRepository users;
    @Autowired private RoleAssignmentRepository roles;
    @Autowired private GuestRepository guests;
    @Autowired private ReservationRepository reservations;
    @Autowired private PaymentRepository payments;
    @Autowired private PricingRuleDefinitionRepository pricingRules;
    @Autowired private OccupancyQueries occupancy;

    private HotelChain chain;
    private Hotel hotel;
    private RoomType standard;
    private RoomType suite;
    private Room room101;
    private Room room102;
    private Room room301;
    private UserAccount staff;
    private Guest guest;

    @BeforeEach
    void createHotel() {
        chain = chains.save(new HotelChain("Lale Otelleri"));
        hotel = hotels.save(new Hotel(chain, "Lale Alsancak", "İzmir", "Konak", 4));
        standard = roomTypes.save(new RoomType(hotel, "Standart", new BigDecimal("1000"), 2));
        suite = roomTypes.save(new RoomType(hotel, "Suit", new BigDecimal("3000"), 4));
        room101 = rooms.save(new Room(standard, "101", 1));
        room102 = rooms.save(new Room(standard, "102", 1));
        room301 = rooms.save(new Room(suite, "301", 3));
        staff = users.save(new UserAccount("resepsiyon@example.com", "hash", "Zeynep Kaya"));
        guest = guests.save(new Guest(chain, "Ayşe Yılmaz", "Ayse@Example.com", "555 000 00 00"));
        em.flush();
    }

    // --- Eşleşmeler ---

    @Test
    void storesReservationWithPricesAdjustmentsAndHistory() {
        Reservation reservation = pending(room101, STAY);
        reservation.applyPricing(nights(STAY, "1000"), List.of(
                new ReservationAdjustment(PricingRuleType.EARLY_BOOKING, new BigDecimal("0.9"), new BigDecimal("-300"))));
        reservation.confirm(staff.getId(), NOW);
        payments.save(new Payment(reservation, PaymentType.CHARGE, reservation.getTotalPrice(), PaymentStatus.SUCCEEDED,
                "SIM-1", "key-1"));
        em.flush();
        em.clear();

        Reservation loaded = reservations.findByCode(reservation.getCode()).orElseThrow();

        assertThat(loaded.getStay()).isEqualTo(STAY);
        assertThat(loaded.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(loaded.getNights()).extracting(ReservationNight::nightDate).containsExactlyElementsOf(STAY.nightDates());
        assertThat(loaded.getAdjustments()).singleElement()
                .satisfies(a -> assertThat(a.amount()).isEqualByComparingTo("-300"));
        assertThat(loaded.getSubtotal()).isEqualByComparingTo("3000");
        assertThat(loaded.getTotalPrice()).isEqualByComparingTo("2700");
        assertThat(loaded.getHistory()).extracting(ReservationHistory::getToStatus)
                .containsExactly(ReservationStatus.PENDING, ReservationStatus.CONFIRMED);
        assertThat(loaded.getVersion()).isNotNull();
        assertThat(payments.findByIdempotencyKey("key-1")).isPresent();
    }

    @Test
    void repricingReplacesNightRows() {
        Reservation reservation = pending(room101, STAY);
        reservation.applyPricing(nights(STAY, "1000"), List.of());
        em.flush();
        reservation.applyPricing(nights(STAY, "1200"), List.of());
        em.flush();
        em.clear();

        Reservation loaded = reservations.findById(reservation.getId()).orElseThrow();

        assertThat(loaded.getNights()).hasSize(3).allSatisfy(n -> assertThat(n.price()).isEqualByComparingTo("1200"));
        assertThat(loaded.getTotalPrice()).isEqualByComparingTo("3600");
    }

    @Test
    void storesAmenitiesAndRoleAssignments() {
        standard.replaceAmenities(amenities.findAllByOrderByName().subList(0, 3));
        roles.save(RoleAssignment.hotelManager(staff, hotel));
        roles.save(RoleAssignment.customer(staff));
        em.flush();
        em.clear();

        assertThat(roomTypes.findById(standard.getId()).orElseThrow().getAmenities()).hasSize(3);
        assertThat(roles.findByUserId(staff.getId())).extracting(RoleAssignment::getRole)
                .containsExactlyInAnyOrder(Role.HOTEL_MANAGER, Role.CUSTOMER);
        assertThat(roles.countByRole(Role.HOTEL_MANAGER)).isEqualTo(1);
    }

    // --- Arama (FR-02) ---

    @Test
    void findsActiveHotelsByCityIgnoringTurkishCase() {
        Hotel closed = hotels.save(new Hotel(chain, "Lale Karşıyaka", "izmir", "Karşıyaka", 3));
        closed.deactivate();
        hotels.save(new Hotel(chain, "Lale Nilüfer", "Bursa", "Nilüfer", 4));
        em.flush();

        assertThat(hotels.findActiveByCity("IZMIR")).containsExactly(hotel);
        assertThat(hotels.findActiveByCity("İzmir")).containsExactly(hotel);
    }

    // --- Müsaitlik (FR-03, FR-04, FR-09) ---

    @Test
    void countsFreeRoomsPerTypeForGuestCount() {
        confirmed(room101, STAY);
        pending(room102, STAY);
        em.flush();

        List<AvailableRoomType> forTwo = rooms.findAvailableInCity("izmir", STAY, 2, NOW);
        List<AvailableRoomType> forThree = rooms.findAvailableInHotel(hotel.getId(), STAY, 3, NOW);

        assertThat(forTwo).extracting(AvailableRoomType::roomType).containsExactly(suite);
        assertThat(forThree).singleElement().satisfies(a -> {
            assertThat(a.roomType()).isEqualTo(suite);
            assertThat(a.freeRooms()).isEqualTo(1);
        });
    }

    @Test
    void expiredPendingCancelledAndOtherDatesDoNotBlock() {
        pending(room101, STAY);
        Reservation cancelled = pending(room102, STAY);
        cancelled.cancel(staff.getId(), NOW, null);
        confirmed(room102, new StayPeriod(STAY.checkOut(), STAY.checkOut().plusDays(2)));
        em.flush();

        Instant afterHold = NOW.plus(Duration.ofMinutes(16));

        assertThat(rooms.findFreeRooms(standard.getId(), STAY, NOW)).containsExactly(room102);
        assertThat(rooms.findFreeRooms(standard.getId(), STAY, afterHold)).containsExactly(room101, room102);
    }

    @Test
    void roomsOutOfServiceOrOfPassiveTypesAreNotOffered() {
        room101.putOutOfService();
        suite.deactivate();
        em.flush();

        assertThat(rooms.findFreeRooms(standard.getId(), STAY, NOW)).containsExactly(room102);
        assertThat(rooms.findAvailableInHotel(hotel.getId(), STAY, 1, NOW))
                .extracting(AvailableRoomType::roomType).containsExactly(standard);
    }

    @Test
    void upgradedBookingBlocksTheRoomItActuallyUses() {
        reservations.save(new Reservation("R-UP", standard, room301, guest, STAY, 2, NOW.plusSeconds(900),
                staff.getId(), NOW));
        em.flush();

        assertThat(rooms.findAvailableInHotel(hotel.getId(), STAY, 3, NOW)).isEmpty();
    }

    /**
     * Sorgu "boş" diyorsa veritabanı aynı odaya yeni rezervasyonu kabul etmeli, "dolu" diyorsa reddetmeli.
     * Süresi dolmuş PENDING tek istisnadır: kayıt durumu değişmeden kısıtta durur. Bu yüzden servis,
     * yeni rezervasyondan önce süresi dolanları iptal eder (Faz 5); test de aynısını yapar.
     */
    @ParameterizedTest
    @EnumSource(ReservationStatus.class)
    void availabilityQueryAgreesWithDatabaseConstraint(ReservationStatus existingStatus) {
        Reservation existing = inStatus(existingStatus);
        em.flush();

        boolean free = rooms.findFreeRooms(standard.getId(), STAY, NOW).contains(room101);
        Reservation competing = pending(room101, STAY);

        if (free) {
            em.flush();
            assertThat(reservations.findById(competing.getId())).isPresent();
        } else {
            assertThat(existing.getStatus()).isIn(ReservationStatus.PENDING, ReservationStatus.CONFIRMED,
                    ReservationStatus.CHECKED_IN);
            assertThatThrownBy(() -> em.flush()).hasMessageContaining("ex_reservation_room_dates");
        }
    }

    @Test
    void expiredHoldIsFoundAndReleasesTheRoomAfterExpiry() {
        Reservation stale = pending(room101, STAY);
        em.flush();
        Instant later = NOW.plus(Duration.ofMinutes(20));

        List<Reservation> expired = reservations.findExpiredHolds(later, 10);
        assertThat(expired).containsExactly(stale);
        expired.forEach(r -> r.expireHold(later));
        em.flush();

        assertThat(reservations.findExpiredHolds(later, 10)).isEmpty();
        pending(room101, STAY, later);
        em.flush();
    }

    // --- Doluluk (FR-05) ---

    @Test
    void computesNightlyOccupancyIncludingEarlyCheckOut() {
        Hotel other = hotels.save(new Hotel(chain, "Lale Nilüfer", "Bursa", "Nilüfer", 4));
        Room otherRoom = rooms.save(new Room(roomTypes.save(new RoomType(other, "Standart", BigDecimal.TEN, 2)), "1", 1));
        Room broken = rooms.save(new Room(standard, "103", 1));
        broken.putOutOfService();

        confirmed(room101, STAY);
        Reservation early = confirmed(room102, STAY);
        early.checkIn(JUNE_10, staff.getId(), JUNE_10.atTime(15, 0).atZone(ISTANBUL).toInstant());
        early.checkOut(staff.getId(), JUNE_10.plusDays(1).atTime(10, 0).atZone(ISTANBUL).toInstant());
        Reservation otherGuest = new Reservation("R-O", otherRoom.getRoomType(), otherRoom, guest, STAY, 1,
                NOW.plusSeconds(900), staff.getId(), NOW);
        reservations.save(otherGuest);
        em.flush();

        List<NightlyOccupancy> nights = occupancy.forHotel(hotel.getId(), STAY, NOW);

        assertThat(nights).extracting(NightlyOccupancy::night).containsExactlyElementsOf(STAY.nightDates());
        assertThat(nights).extracting(NightlyOccupancy::sellableRooms).containsOnly(3L);
        assertThat(nights).extracting(NightlyOccupancy::occupiedRooms).containsExactly(2L, 1L, 1L);
        assertThat(nights.getFirst().percent()).isEqualTo(66);
        assertThat(occupancy.forHotel(hotel.getId(), STAY, NOW.plus(Duration.ofDays(1))))
                .extracting(NightlyOccupancy::occupiedRooms).containsExactly(2L, 1L, 1L);

        List<NightlyOccupancy> chainNights = occupancy.forChain(chain.getId(), STAY, NOW);
        assertThat(chainNights).extracting(NightlyOccupancy::sellableRooms).containsOnly(4L);
        assertThat(chainNights).extracting(NightlyOccupancy::occupiedRooms).containsExactly(3L, 2L, 2L);
    }

    @Test
    void hotelWithoutRoomsHasZeroOccupancy() {
        Hotel empty = hotels.save(new Hotel(chain, "Boş Otel", "İzmir", "Konak", 3));
        em.flush();

        assertThat(occupancy.forHotel(empty.getId(), STAY, NOW))
                .allSatisfy(n -> assertThat(n.rate()).isEqualByComparingTo("0"));
    }

    // --- Misafir geçmişi ve sadakat (FR-07) ---

    @Test
    void listsGuestHistoryNewestFirstAndCountsCompletedStays() {
        StayPeriod may = new StayPeriod(LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 3));
        StayPeriod july = new StayPeriod(LocalDate.of(2027, 7, 1), LocalDate.of(2027, 7, 3));
        Reservation done = confirmed(room101, may);
        done.checkIn(may.checkIn(), staff.getId(), NOW);
        done.checkOut(staff.getId(), NOW);
        confirmed(room101, july);
        confirmed(room101, STAY);
        em.flush();

        assertThat(reservations.findByGuestIdOrderByStayCheckInDesc(guest.getId(), PageRequest.of(0, 10)))
                .extracting(r -> r.getStay().checkIn())
                .containsExactly(july.checkIn(), STAY.checkIn(), may.checkIn());
        assertThat(reservations.countCompletedStays(guest.getId())).isEqualTo(1);
    }

    // --- Kimlik, misafir ve fiyat kuralları ---

    @Test
    void findsAccountByEmailIgnoringCase() {
        assertThat(users.findByEmail("RESEPSIYON@example.com")).contains(staff);
    }

    @Test
    void findsGuestRecordOfAccountPerChain() {
        UserAccount customer = users.save(new UserAccount("ali@example.com", "hash", "Ali Veli"));
        Guest linked = guests.save(Guest.forAccount(chain, customer, "555 111 22 33"));
        em.flush();

        assertThat(guests.findByChainIdAndUserId(chain.getId(), customer.getId())).contains(linked);
        assertThat(guests.findByChainAndEmail(chain.getId(), "ayse@EXAMPLE.com")).containsExactly(guest);
    }

    @Test
    void findsActiveRulesOfChainAndHotelOnly() {
        Hotel other = hotels.save(new Hotel(chain, "Lale Nilüfer", "Bursa", "Nilüfer", 4));
        PricingRuleDefinition chainSeason = pricingRules.save(
                PricingRuleDefinition.season(chain, null, Month.JUNE, Month.AUGUST, new BigDecimal("1.3")));
        PricingRuleDefinition hotelLongStay = pricingRules.save(
                PricingRuleDefinition.threshold(chain, hotel, PricingRuleType.LONG_STAY, 5, new BigDecimal("0.9")));
        pricingRules.save(PricingRuleDefinition.threshold(chain, other, PricingRuleType.LONG_STAY, 7,
                new BigDecimal("0.92")));
        PricingRuleDefinition inactive = pricingRules.save(
                PricingRuleDefinition.threshold(chain, null, PricingRuleType.LOYALTY, 3, new BigDecimal("0.95")));
        inactive.deactivate();
        em.flush();

        assertThat(pricingRules.findActiveForHotel(chain.getId(), hotel.getId()))
                .containsExactlyInAnyOrder(chainSeason, hotelLongStay);
    }

    @Test
    void concurrentChangesAreDetectedByVersion() {
        Long before = hotel.getVersion();
        hotel.rename("Lale Alsancak Palas");
        em.flush();

        assertThat(hotel.getVersion()).isGreaterThan(before);
    }

    // --- Yardımcılar ---

    private Reservation pending(Room room, StayPeriod stay) {
        return pending(room, stay, NOW);
    }

    private Reservation pending(Room room, StayPeriod stay, Instant now) {
        return reservations.save(new Reservation("R-" + UUID.randomUUID().toString().substring(0, 8), standard, room,
                guest, stay, 2, now.plus(Duration.ofMinutes(15)), staff.getId(), now));
    }

    private Reservation confirmed(Room room, StayPeriod stay) {
        Reservation reservation = pending(room, stay);
        reservation.applyPricing(nights(stay, "1000"), List.of());
        reservation.confirm(staff.getId(), NOW);
        return reservation;
    }

    private Reservation inStatus(ReservationStatus status) {
        Reservation reservation = status == ReservationStatus.PENDING ? pending(room101, STAY) : confirmed(room101, STAY);
        UUID by = staff.getId();
        switch (status) {
            case CHECKED_IN -> reservation.checkIn(JUNE_10, by, NOW);
            case CHECKED_OUT -> {
                reservation.checkIn(JUNE_10, by, NOW);
                reservation.checkOut(by, NOW);
            }
            case CANCELLED -> reservation.cancel(by, NOW, null);
            case NO_SHOW -> reservation.markNoShow(JUNE_10.plusDays(1), by, NOW);
            default -> {
            }
        }
        return reservation;
    }

    private static List<ReservationNight> nights(StayPeriod stay, String price) {
        BigDecimal amount = new BigDecimal(price);
        return stay.nightDates().stream()
                .map(d -> new ReservationNight(d, amount, BigDecimal.ONE, BigDecimal.ONE, amount))
                .toList();
    }
}
