package com.marun.hotel.web;

import com.marun.hotel.TestClock;
import com.marun.hotel.TestcontainersConfiguration;
import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Grant;
import com.marun.hotel.service.AccountService;
import com.marun.hotel.service.ChainService;
import com.marun.hotel.service.HotelService;
import com.marun.hotel.service.HotelService.HotelDetails;
import com.marun.hotel.service.RoomService;
import com.marun.hotel.service.RoomService.RoomTypeDetails;
import com.marun.hotel.service.StaffAccount;
import com.marun.hotel.service.Views.ChainView;
import com.marun.hotel.service.Views.HotelView;
import com.marun.hotel.service.Views.RoomTypeView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gerçek HTTP üzerinden API testleri. Her test için bir zincir, İzmir'de benzersiz adlı bir şehirde bir otel ve
 * 3 standart oda (1000 TL) kurulur. Saat 1 Mart 2027 12:00 (Türkiye); token'lar da bu saate göre üretilir ve
 * doğrulanır. OpenAPI dokümanı bu testlerde açıktır.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"springdoc.api-docs.enabled=true"})
abstract class ApiTestBase {

    static final Instant START = Instant.parse("2027-03-01T09:00:00Z");
    static final LocalDate MARCH_10 = LocalDate.of(2027, 3, 10);
    static final String PASSWORD = "Test.Sifre.2026";

    /** Servis çağrılarıyla kurulum için; HTTP'de kullanılmaz. */
    static final CurrentUser SETUP = new CurrentUser(UUID.randomUUID(), "setup@test.example", false,
            List.of(Grant.superAdmin()));

    record Response(int status, JsonNode body, HttpHeaders headers) {

        String code() {
            return body == null ? null : body.path("code").asString();
        }

        String text(String field) {
            return body.path(field).asString();
        }
    }

    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired TestClock clock;
    @Autowired JdbcTemplate jdbc;
    @Autowired ChainService chains;
    @Autowired HotelService hotels;
    @Autowired RoomService rooms;
    @Autowired AccountService accounts;

    RestClient http;
    String suffix;
    String city;
    ChainView chain;
    HotelView hotel;
    RoomTypeView standard;

    @BeforeEach
    void createHotel() {
        clock.set(START);
        http = RestClient.builder().baseUrl("http://localhost:" + port).build();
        suffix = UUID.randomUUID().toString().substring(0, 8);
        // Örnek veride oteli olmayan bir il; aramalarda yalnızca bu testin otelleri görünür.
        city = "Bayburt";
        chain = chains.create(SETUP, "API Zinciri " + suffix);
        hotel = hotels.create(SETUP, chain.id(), new HotelDetails("API Otel " + suffix, city, "Merkez", null, null, 4,
                null, null));
        standard = rooms.createRoomType(SETUP, hotel.id(),
                new RoomTypeDetails("Standart", null, new BigDecimal("1000"), 2, null));
        for (int i = 1; i <= 3; i++) {
            rooms.createRoom(SETUP, standard.id(), "10" + i, 1);
        }
    }

    @AfterEach
    void deleteHotel() {
        clock.reset();
        String hotelIds = "SELECT id FROM hotel WHERE chain_id = ?";
        String reservations = "SELECT id FROM reservation WHERE hotel_id IN (" + hotelIds + ")";
        for (String table : List.of("payment", "reservation_night", "reservation_adjustment",
                "reservation_history")) {
            jdbc.update("DELETE FROM " + table + " WHERE reservation_id IN (" + reservations + ")", chain.id());
        }
        jdbc.update("DELETE FROM reservation WHERE hotel_id IN (" + hotelIds + ")", chain.id());
        jdbc.update("DELETE FROM guest WHERE chain_id = ?", chain.id());
        String users = "SELECT id FROM user_account WHERE email LIKE ?";
        String pattern = "%-" + suffix + "@test.example";
        jdbc.update("DELETE FROM refresh_token WHERE user_id IN (" + users + ")", pattern);
        jdbc.update("DELETE FROM role_assignment WHERE user_id IN (" + users + ")", pattern);
        jdbc.update("DELETE FROM user_account WHERE email LIKE ?", pattern);
        jdbc.update("DELETE FROM room WHERE hotel_id IN (" + hotelIds + ")", chain.id());
        jdbc.update("DELETE FROM room_type WHERE hotel_id IN (" + hotelIds + ")", chain.id());
        jdbc.update("DELETE FROM pricing_rule WHERE chain_id = ?", chain.id());
        jdbc.update("DELETE FROM hotel WHERE chain_id = ?", chain.id());
        jdbc.update("DELETE FROM hotel_chain WHERE id = ?", chain.id());
    }

    // --- Hesaplar ---

    String email(String name) {
        return name + "-" + suffix + "@test.example";
    }

    /** HTTP ile kayıt olur ve giriş yapar; access token döner. */
    String registerCustomer(String name) {
        Response registered = post("/api/v1/auth/register", null, Map.of("email", email(name), "password",
                PASSWORD, "fullName", name, "phone", "0555 000 00 00"));
        if (registered.status() != 201) {
            throw new IllegalStateException("Kayıt başarısız: " + registered);
        }
        return login(email(name), PASSWORD);
    }

    /** Personel hesabı açar, geçici şifreyle giriş yapıp şifreyi değiştirir; access token döner. */
    String staff(String name, Role role, UUID scopeId) {
        StaffAccount account = accounts.createStaff(SETUP, email(name), name, null, role, scopeId);
        String temporary = login(account.email(), account.temporaryPassword());
        Response changed = post("/api/v1/me/password", temporary, Map.of("currentPassword",
                account.temporaryPassword(), "newPassword", PASSWORD));
        if (changed.status() != 204) {
            throw new IllegalStateException("Şifre değişmedi: " + changed);
        }
        return login(account.email(), PASSWORD);
    }

    String login(String email, String password) {
        Response response = post("/api/v1/auth/login", null, Map.of("email", email, "password", password));
        if (response.status() != 200) {
            throw new IllegalStateException("Giriş başarısız: " + response);
        }
        return response.text("accessToken");
    }

    // --- HTTP ---

    Response get(String path, String token) {
        return send(HttpMethod.GET, path, token, null, Map.of());
    }

    Response post(String path, String token, Object body) {
        return send(HttpMethod.POST, path, token, body, Map.of());
    }

    Response patch(String path, String token, Object body) {
        return send(HttpMethod.PATCH, path, token, body, Map.of());
    }

    Response send(HttpMethod method, String path, String token, Object body, Map<String, String> headers) {
        RestClient.RequestBodySpec request = http.method(method).uri(path)
                .headers(h -> {
                    if (token != null) {
                        h.setBearerAuth(token);
                    }
                    headers.forEach(h::set);
                });
        if (body instanceof String raw) {
            request.contentType(MediaType.APPLICATION_JSON).body(raw);
        } else if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
        }
        return request.exchange((req, res) -> {
            byte[] bytes = res.getBody().readAllBytes();
            JsonNode node = bytes.length == 0 ? null : json.readTree(bytes);
            return new Response(res.getStatusCode().value(), node, res.getHeaders());
        });
    }

    /** Sıralı JSON nesnesi; {@code null} değerlere izin verir. */
    static Map<String, Object> body(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
