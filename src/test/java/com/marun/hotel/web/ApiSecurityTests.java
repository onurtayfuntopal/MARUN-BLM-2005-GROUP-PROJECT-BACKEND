package com.marun.hotel.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.service.HotelService.HotelDetails;
import com.marun.hotel.service.Views.HotelView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Token'sız istek, kapsam dışı kayıt, hata biçimi, giriş sınırı ve OpenAPI sözleşmesi. */
class ApiSecurityTests extends ApiTestBase {

    /** Giriş gerektirmeyen işlemler (docs/phases/06-api.md). */
    private static final Set<String> PUBLIC = Set.of(
            "POST /api/v1/auth/register", "POST /api/v1/auth/login", "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout", "GET /api/v1/hotels", "GET /api/v1/hotels/{id}",
            "GET /api/v1/availability", "POST /api/v1/quotes", "GET /api/v1/cities");

    /** Entity sınıflarının adları; OpenAPI şemalarında görünmemeli. */
    private static final Set<String> ENTITIES = Set.of("UserAccount", "RoleAssignment", "RefreshToken", "Hotel",
            "HotelChain", "RoomType", "Room", "Guest", "Reservation", "Payment", "PricingRuleDefinition",
            "MediaFile", "ReservationHistory");

    @Test
    void everyNonPublicOperationRequiresAToken() {
        JsonNode paths = get("/v3/api-docs", null).body().path("paths");
        List<String> checked = new ArrayList<>();
        for (String path : paths.propertyNames()) {
            String concrete = path.replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
            for (String method : paths.path(path).propertyNames()) {
                String operation = method.toUpperCase() + " " + path;
                Response response = send(HttpMethod.valueOf(method.toUpperCase()), concrete, null, "{}", Map.of());
                if (PUBLIC.contains(operation)) {
                    assertThat(response.status()).as(operation).isNotEqualTo(401);
                } else {
                    assertThat(response.status()).as(operation).isEqualTo(401);
                    assertThat(response.code()).as(operation).isEqualTo("UNAUTHENTICATED");
                }
                checked.add(operation);
            }
        }
        assertThat(checked).hasSizeGreaterThan(40).containsAll(PUBLIC);
    }

    @Test
    void invalidTokenIsRejected() {
        Response response = get("/api/v1/me", "not-a-jwt");

        assertThat(response.status()).isEqualTo(401);
        assertThat(response.headers().getFirst("WWW-Authenticate")).startsWith("Bearer");
    }

    @Test
    void outOfScopeRecordsAreNotFound() {
        String owner = registerCustomer("sahip");
        String stranger = registerCustomer("yabanci");
        HotelView otherHotel = hotels.create(SETUP, chain.id(), new HotelDetails("Diğer " + suffix, city, "Merkez",
                null, null, 3, null, null));
        String otherReceptionist = staff("diger", Role.RECEPTIONIST, otherHotel.id());
        String id = post("/api/v1/reservations", owner, Map.of("roomTypeId", standard.id(), "checkIn",
                MARCH_10.toString(), "checkOut", MARCH_10.plusDays(1).toString(), "guests", 1)).text("id");

        for (String token : List.of(stranger, otherReceptionist)) {
            Response response = get("/api/v1/reservations/" + id, token);
            assertThat(response.status()).isEqualTo(404);
            assertThat(response.code()).isEqualTo("NOT_FOUND");
        }
        assertThat(get("/api/v1/admin/hotels/" + hotel.id() + "/rooms", otherReceptionist).status())
                .isEqualTo(404);
        // Yanlış rol: 403.
        Response forbidden = post("/api/v1/reservations/" + id + "/check-in", owner, null);
        assertThat(forbidden.status()).isEqualTo(403);
        assertThat(forbidden.code()).isEqualTo("FORBIDDEN");
        assertThat(get("/api/v1/admin/users", otherReceptionist).status()).isEqualTo(403);
    }

    @Test
    void temporaryPasswordAllowsOnlyAccountEndpoints() {
        var account = accounts.createStaff(SETUP, email("gecici"), "Geçici", null, Role.HOTEL_MANAGER, hotel.id());
        String token = login(account.email(), account.temporaryPassword());

        Response blocked = get("/api/v1/admin/hotels", token);
        assertThat(blocked.status()).isEqualTo(403);
        assertThat(blocked.code()).isEqualTo("PASSWORD_CHANGE_REQUIRED");
        assertThat(get("/api/v1/me", token).body().path("mustChangePassword").asBoolean()).isTrue();

        assertThat(post("/api/v1/me/password", token, Map.of("currentPassword", account.temporaryPassword(),
                "newPassword", PASSWORD)).status()).isEqualTo(204);
        String fresh = login(account.email(), PASSWORD);
        Response allowed = get("/api/v1/admin/hotels", fresh);
        assertThat(allowed.status()).isEqualTo(200);
        assertThat(allowed.body()).extracting(h -> h.path("id").asString()).containsExactly(hotel.id().toString());
    }

    @Test
    void errorsAreProblemDetailsWithACode() {
        Response invalid = post("/api/v1/auth/register", null, Map.of("email", "not-an-email", "password", "kisa",
                "fullName", ""));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.code()).isEqualTo("VALIDATION_FAILED");
        assertThat(invalid.body().path("errors")).extracting(e -> e.path("field").asString())
                .contains("email", "password", "fullName");
        assertThat(invalid.body().path("status").asInt()).isEqualTo(400);

        String token = registerCustomer("hata");
        assertThat(get("/api/v1/reservations/not-a-uuid", token).code()).isEqualTo("VALIDATION_FAILED");
        assertThat(post("/api/v1/reservations", token, "{bozuk").code()).isEqualTo("VALIDATION_FAILED");
        Response missing = get("/api/v1/reservations/" + UUID.randomUUID(), token);
        assertThat(missing.status()).isEqualTo(404);
        assertThat(missing.code()).isEqualTo("NOT_FOUND");
        assertThat(get("/api/v1/olmayan-adres", token).code()).isEqualTo("NOT_FOUND");

        Response taken = post("/api/v1/auth/register", null, Map.of("email", email("hata"), "password", PASSWORD,
                "fullName", "Tekrar"));
        assertThat(taken.status()).isEqualTo(409);
        assertThat(taken.code()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void loginLimitUsesTheForwardedAddressFromTheTrustedProxy() {
        registerCustomer("limit");
        Map<String, String> attacker = Map.of("X-Forwarded-For", "203.0.113.7");
        for (int i = 0; i < 5; i++) {
            assertThat(send(HttpMethod.POST, "/api/v1/auth/login", null,
                    Map.of("email", email("limit"), "password", "Yanlis.Sifre"), attacker).status()).isEqualTo(401);
        }

        Response blocked = send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", email("limit"), "password", PASSWORD), attacker);
        assertThat(blocked.status()).isEqualTo(429);
        assertThat(blocked.code()).isEqualTo("TOO_MANY_ATTEMPTS");

        Response otherClient = send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", email("limit"), "password", PASSWORD), Map.of("X-Forwarded-For", "203.0.113.8"));
        assertThat(otherClient.status()).isEqualTo(200);
    }

    @Test
    void openApiDocumentIsTheContract() {
        Response docs = get("/v3/api-docs", null);
        assertThat(docs.status()).isEqualTo(200);
        String text = docs.body().toString();

        JsonNode schemas = docs.body().path("components").path("schemas");
        assertThat(schemas.propertyNames()).doesNotContainAnyElementsOf(ENTITIES)
                .contains("ReservationView", "PriceQuote", "AccountProfile", "AuthTokens", "PageResponseReservationView");
        assertThat(text).doesNotContainIgnoringCase("passwordHash").doesNotContain("tokenHash")
                .doesNotContain("objectKey");
        // Tutarlar metin olarak tanımlı.
        assertThat(schemas.path("PriceQuote").path("properties").path("total").path("type").asString())
                .isEqualTo("string");
        assertThat(docs.body().path("components").path("securitySchemes").has("bearer")).isTrue();
        // Yanıt alanları zorunlu; istek alanları doğrulamaya göre.
        assertThat(schemas.path("ReservationView").path("required")).extracting(JsonNode::asString)
                .contains("id", "status", "total", "roomId");
        assertThat(schemas.path("RegisterRequest").path("required")).extracting(JsonNode::asString)
                .doesNotContain("phone");
        // Her işlemin bir özeti var.
        JsonNode paths = docs.body().path("paths");
        for (String path : paths.propertyNames()) {
            for (String method : paths.path(path).propertyNames()) {
                assertThat(paths.path(path).path(method).path("summary").asString())
                        .as(method + " " + path).isNotBlank();
            }
        }
    }
}
