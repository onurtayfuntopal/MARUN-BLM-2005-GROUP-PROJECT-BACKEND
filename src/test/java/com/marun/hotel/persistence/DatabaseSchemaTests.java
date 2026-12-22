package com.marun.hotel.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marun.hotel.TestcontainersConfiguration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** İş kurallarının uygulama kodundan bağımsız olarak veritabanında da korunduğunu doğrular. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class DatabaseSchemaTests {

    private static final LocalDate JUNE_10 = LocalDate.of(2027, 6, 10);

    @Autowired
    private JdbcTemplate jdbc;

    private UUID chain;
    private UUID hotel;
    private UUID roomType;
    private UUID room;
    private UUID user;
    private UUID guest;

    @BeforeEach
    void createBaseData() {
        chain = insert("INSERT INTO hotel_chain (name) VALUES ('Zincir') RETURNING id");
        hotel = insertHotel(chain, "Otel A");
        roomType = insertRoomType(hotel);
        room = insertRoom(hotel, roomType, "101");
        user = insertUser("ayse@example.com");
        guest = insertGuest(chain, null);
    }

    // --- Rezervasyon çakışması ---

    @ParameterizedTest
    @CsvSource({
            "0, 3",   // aynı tarihler
            "1, 2",   // içinde
            "-1, 4",  // kapsıyor
            "-2, 1",  // başına taşıyor
            "2, 5"    // sonuna taşıyor
    })
    void rejectsOverlappingActiveReservations(int startOffset, int endOffset) {
        reserve(room, JUNE_10, JUNE_10.plusDays(3), "CONFIRMED");

        assertViolates("ex_reservation_room_dates",
                () -> reserve(room, JUNE_10.plusDays(startOffset), JUNE_10.plusDays(endOffset), "PENDING"));
    }

    @Test
    void acceptsBackToBackStaysAndOtherRooms() {
        reserve(room, JUNE_10, JUNE_10.plusDays(3), "CONFIRMED");

        reserve(room, JUNE_10.plusDays(3), JUNE_10.plusDays(5), "CONFIRMED");
        reserve(room, JUNE_10.minusDays(2), JUNE_10, "CONFIRMED");
        reserve(insertRoom(hotel, roomType, "102"), JUNE_10, JUNE_10.plusDays(3), "CONFIRMED");

        assertThat(count("reservation")).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELLED", "NO_SHOW", "CHECKED_OUT"})
    void closedReservationsReleaseTheRoom(String closedStatus) {
        reserve(room, JUNE_10, JUNE_10.plusDays(3), closedStatus);

        reserve(room, JUNE_10, JUNE_10.plusDays(3), "CONFIRMED");

        assertThat(count("reservation")).isEqualTo(2);
    }

    @Test
    void reactivatingACancelledReservationIsCheckedToo() {
        UUID cancelled = reserve(room, JUNE_10, JUNE_10.plusDays(3), "CANCELLED");
        reserve(room, JUNE_10, JUNE_10.plusDays(3), "CONFIRMED");

        assertViolates("ex_reservation_room_dates",
                () -> jdbc.update("UPDATE reservation SET status = 'CONFIRMED' WHERE id = ?", cancelled));
    }

    @Test
    void rejectsSecondCheckInWhilePreviousGuestIsStillInTheRoom() {
        reserve(room, JUNE_10, JUNE_10.plusDays(3), "CHECKED_IN");

        assertViolates("ux_reservation_room_checked_in",
                () -> reserve(room, JUNE_10.plusDays(3), JUNE_10.plusDays(5), "CHECKED_IN"));
    }

    @Test
    void rejectsRoomTypeCapacityAboveSeven() {
        assertViolates("ck_room_type_capacity", () -> insert("""
                INSERT INTO room_type (hotel_id, name, base_price, capacity)
                VALUES (?, 'Büyük', 1000, 8) RETURNING id
                """, hotel));
    }

    @Test
    void rejectsCheckOutOnCheckInDay() {
        assertViolates("ck_reservation_dates", () -> reserve(room, JUNE_10, JUNE_10, "CONFIRMED"));
    }

    @Test
    void rejectsPendingReservationWithoutHoldExpiry() {
        UUID pending = reserve(room, JUNE_10, JUNE_10.plusDays(1), "PENDING");

        assertViolates("ck_reservation_status_times",
                () -> jdbc.update("UPDATE reservation SET hold_expires_at = NULL WHERE id = ?", pending));
    }

    // --- Otel tutarlılığı ---

    @Test
    void rejectsRoomWithRoomTypeOfAnotherHotel() {
        UUID otherHotel = insertHotel(chain, "Otel B");

        assertViolates("fk_room_room_type", () -> insertRoom(otherHotel, roomType, "101"));
    }

    @Test
    void rejectsReservationForRoomOfAnotherHotel() {
        UUID otherHotel = insertHotel(chain, "Otel B");
        UUID otherRoom = insertRoom(otherHotel, insertRoomType(otherHotel), "101");

        assertViolates("fk_reservation_room",
                () -> reserve(otherRoom, JUNE_10, JUNE_10.plusDays(1), "CONFIRMED"));
    }

    @Test
    void rejectsDuplicateRoomNumberInSameHotel() {
        assertViolates("uq_room_number", () -> insertRoom(hotel, roomType, "101"));
    }

    // --- Kimlik ---

    @ParameterizedTest
    @CsvSource({
            "SUPER_ADMIN, false, false",
            "CUSTOMER, false, false",
            "CHAIN_ADMIN, true, false",
            "HOTEL_MANAGER, false, true",
            "RECEPTIONIST, false, true"
    })
    void acceptsRolesWithTheirOwnScope(String role, boolean withChain, boolean withHotel) {
        assignRole(role, withChain, withHotel);

        assertThat(count("role_assignment")).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            "SUPER_ADMIN, true, false",
            "CUSTOMER, false, true",
            "CHAIN_ADMIN, false, false",
            "CHAIN_ADMIN, true, true",
            "HOTEL_MANAGER, false, false",
            "HOTEL_MANAGER, true, false",
            "RECEPTIONIST, false, false",
            "UNKNOWN, false, false"
    })
    void rejectsRolesWithWrongScope(String role, boolean withChain, boolean withHotel) {
        assertViolates("ck_role_assignment_scope", () -> assignRole(role, withChain, withHotel));
    }

    @Test
    void rejectsDuplicateRoleAssignmentEvenWhenScopeIsEmpty() {
        assignRole("SUPER_ADMIN", false, false);

        assertViolates("uq_role_assignment", () -> assignRole("SUPER_ADMIN", false, false));
    }

    @Test
    void emailIsUniqueIgnoringCase() {
        assertViolates("ux_user_account_email", () -> insertUser("AYSE@example.com"));
    }

    @Test
    void accountHasOneGuestRecordPerChain() {
        insertGuest(chain, user);
        insertGuest(insert("INSERT INTO hotel_chain (name) VALUES ('Diğer') RETURNING id"), user);

        assertViolates("ux_guest_chain_user", () -> insertGuest(chain, user));
    }

    // --- Ödeme, fiyat ve görsel ---

    @Test
    void rejectsSamePaymentTwice() {
        UUID reservation = reserve(room, JUNE_10, JUNE_10.plusDays(1), "CONFIRMED");
        pay(reservation, "key-1");

        assertViolates("uq_payment_idempotency_key", () -> pay(reservation, "key-1"));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "SEASON, null, null, null, ck_pricing_rule_parameters",
            "SEASON, null, 6, null, ck_pricing_rule_parameters",
            "SEASON, null, 6, 13, ck_pricing_rule_months",
            "LOYALTY, null, null, null, ck_pricing_rule_parameters",
            "LONG_STAY, 7, 6, 8, ck_pricing_rule_parameters",
            "OCCUPANCY, 101, null, null, ck_pricing_rule_threshold",
            "EARLY_BOOKING, 0, null, null, ck_pricing_rule_threshold"
    })
    void rejectsIncompletePricingRules(String type, Integer threshold, Integer start, Integer end, String constraint) {
        assertViolates(constraint, () -> insertPricingRule(chain, null, type, threshold, start, end));
    }

    @Test
    void rejectsAmbiguousActivePricingRules() {
        insertPricingRule(chain, null, "LONG_STAY", 7, null, null);
        insertPricingRule(chain, null, "LONG_STAY", 14, null, null);
        insertPricingRule(chain, hotel, "LONG_STAY", 7, null, null);
        insertPricingRule(chain, null, "SEASON", null, 12, 2);

        assertViolates("ux_pricing_rule_active_threshold",
                () -> insertPricingRule(chain, null, "LONG_STAY", 7, null, null));
    }

    @Test
    void rejectsPricingRuleForHotelOfAnotherChain() {
        UUID otherChain = insert("INSERT INTO hotel_chain (name) VALUES ('Diğer') RETURNING id");

        assertViolates("fk_pricing_rule_hotel",
                () -> insertPricingRule(otherChain, hotel, "LONG_STAY", 7, null, null));
    }

    @Test
    void allowsOneCoverPerHotelAndRoomType() {
        insertCover("a.jpg", null);
        insertCover("b.jpg", roomType);

        assertViolates("ux_media_file_hotel_cover", () -> insertCover("c.jpg", null));
    }

    // --- Şemanın geneli ---

    @Test
    void amenitiesAreSeeded() {
        assertThat(count("amenity")).isEqualTo(11);
    }

    /** PostgreSQL yabancı anahtarları kendiliğinden indekslemez. */
    @Test
    void everyForeignKeyStartsAnIndex() {
        List<String> unindexed = jdbc.queryForList("""
                SELECT c.conrelid::regclass || '.' || c.conname
                FROM pg_constraint c
                WHERE c.contype = 'f'
                  AND c.connamespace = 'public'::regnamespace
                  AND NOT EXISTS (
                      SELECT 1 FROM pg_index i
                      WHERE i.indrelid = c.conrelid AND i.indpred IS NULL AND i.indkey[0] = c.conkey[1])
                """, String.class);

        assertThat(unindexed).isEmpty();
    }

    // --- Yardımcılar ---

    private void assertViolates(String constraint, Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("\"" + constraint + "\"");
    }

    private UUID insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, UUID.class, args);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private UUID insertHotel(UUID chainId, String name) {
        return insert("""
                INSERT INTO hotel (chain_id, name, city, city_key, address, star_rating)
                VALUES (?, ?, 'İzmir', 'izmir', 'Adres', 4) RETURNING id
                """, chainId, name);
    }

    private UUID insertRoomType(UUID hotelId) {
        return insert("""
                INSERT INTO room_type (hotel_id, name, base_price, capacity)
                VALUES (?, 'Standart', 1000, 2) RETURNING id
                """, hotelId);
    }

    private UUID insertRoom(UUID hotelId, UUID roomTypeId, String number) {
        return insert("INSERT INTO room (hotel_id, room_type_id, room_number, floor) VALUES (?, ?, ?, 1) RETURNING id",
                hotelId, roomTypeId, number);
    }

    private UUID insertUser(String email) {
        return insert("INSERT INTO user_account (email, password_hash, full_name) VALUES (?, 'hash', 'Ayşe') RETURNING id",
                email);
    }

    private UUID insertGuest(UUID chainId, UUID userId) {
        return insert("""
                INSERT INTO guest (chain_id, user_id, full_name, email, phone)
                VALUES (?, ?, 'Ayşe', 'ayse@example.com', '555') RETURNING id
                """, chainId, userId);
    }

    private UUID reserve(UUID roomId, LocalDate checkIn, LocalDate checkOut, String status) {
        return insert("""
                INSERT INTO reservation (code, hotel_id, room_type_id, room_id, guest_id, check_in_date, check_out_date,
                                         guest_count, status, subtotal, total_price, hold_expires_at,
                                         actual_check_in_at, actual_check_out_at, cancelled_at, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, 2, ?, 1000, 1000, now(), now(), now(), now(), ?) RETURNING id
                """, UUID.randomUUID().toString().substring(0, 18), hotel, roomType, roomId, guest, checkIn, checkOut,
                status, user);
    }

    private void assignRole(String role, boolean withChain, boolean withHotel) {
        insert("INSERT INTO role_assignment (user_id, role, chain_id, hotel_id) VALUES (?, ?, ?, ?) RETURNING id",
                user, role, withChain ? chain : null, withHotel ? hotel : null);
    }

    private void pay(UUID reservationId, String key) {
        insert("""
                INSERT INTO payment (reservation_id, type, amount, status, idempotency_key)
                VALUES (?, 'CHARGE', 1000, 'SUCCEEDED', ?) RETURNING id
                """, reservationId, key);
    }

    private void insertPricingRule(UUID chainId, UUID hotelId, String type, Integer threshold, Integer start,
                                   Integer end) {
        insert("""
                INSERT INTO pricing_rule (chain_id, hotel_id, type, threshold, start_month, end_month, multiplier)
                VALUES (?, ?, ?, ?, ?, ?, 0.9) RETURNING id
                """, chainId, hotelId, type, threshold, start, end);
    }

    private void insertCover(String key, UUID roomTypeId) {
        insert("""
                INSERT INTO media_file (hotel_id, room_type_id, object_key, content_type, size_bytes, is_cover)
                VALUES (?, ?, ?, 'image/jpeg', 100, true) RETURNING id
                """, hotel, roomTypeId, key);
    }
}
