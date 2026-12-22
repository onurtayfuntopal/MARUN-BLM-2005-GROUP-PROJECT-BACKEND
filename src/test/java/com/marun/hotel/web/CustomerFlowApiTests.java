package com.marun.hotel.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.marun.hotel.domain.identity.Role;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/** Arama → rezervasyon → ödeme → check-in → check-out, gerçek HTTP üzerinden. */
class CustomerFlowApiTests extends ApiTestBase {

    @Test
    void customerBooksPaysAndStays() {
        String customer = registerCustomer("musteri");
        String checkIn = MARCH_10.toString();
        String checkOut = MARCH_10.plusDays(2).toString();

        // Arama herkese açık.
        Response hotelsInCity = get("/api/v1/hotels?city=" + city.toLowerCase(), null);
        assertThat(hotelsInCity.status()).isEqualTo(200);
        assertThat(hotelsInCity.body().get(0).path("id").asString()).isEqualTo(hotel.id().toString());

        // Şehir verilmezse tüm aktif oteller döner (ana sayfa listesi).
        Response allHotels = get("/api/v1/hotels", null);
        assertThat(allHotels.status()).isEqualTo(200);
        assertThat(allHotels.body().findValuesAsString("id")).contains(hotel.id().toString());

        Response cities = get("/api/v1/cities", null);
        assertThat(cities.status()).isEqualTo(200);
        assertThat(cities.body()).hasSize(81);
        assertThat(cities.body().get(0).asString()).isEqualTo("Adana");

        Response detail = get("/api/v1/hotels/" + hotel.id(), null);
        assertThat(detail.body().path("roomTypes")).hasSize(1);
        assertThat(detail.body().path("roomTypes").get(0).path("roomType").path("basePrice").isString()).isTrue();

        Response offers = get("/api/v1/availability?city=" + city + "&checkIn=" + checkIn + "&checkOut=" + checkOut
                + "&guests=2", customer);
        assertThat(offers.status()).isEqualTo(200);
        JsonNode offer = offers.body().get(0);
        assertThat(offer.path("freeRooms").asInt()).isEqualTo(3);
        // Tutarlar ondalık metin olarak döner.
        assertThat(offer.path("quote").path("total").isString()).isTrue();
        assertThat(offer.path("quote").path("total").asString()).isEqualTo("2000.00");

        Response quote = post("/api/v1/quotes", null, Map.of("roomTypeId", standard.id(), "checkIn", checkIn,
                "checkOut", checkOut, "guests", 2));
        assertThat(quote.status()).isEqualTo(200);
        assertThat(quote.body().path("nights")).hasSize(2);
        assertThat(quote.text("total")).isEqualTo("2000.00");

        // Fiyat değiştiyse 409.
        Response stale = post("/api/v1/reservations", customer, Map.of("roomTypeId", standard.id(), "checkIn",
                checkIn, "checkOut", checkOut, "guests", 2, "expectedTotal", "1999.00"));
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("PRICE_CHANGED");
        assertThat(stale.headers().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);

        Response created = post("/api/v1/reservations", customer, Map.of("roomTypeId", standard.id(), "checkIn",
                checkIn, "checkOut", checkOut, "guests", 2, "expectedTotal", "2000.00"));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("status")).isEqualTo("PENDING");
        assertThat(created.text("holdExpiresAt")).isEqualTo("2027-03-01T09:15:00Z");
        String id = created.text("id");

        // Ödeme: anahtar zorunlu, reddedilen ödeme 422, aynı anahtar ilk sonucu döner.
        Response noKey = post("/api/v1/reservations/" + id + "/payments", customer, Map.of("scenario", "SUCCESS"));
        assertThat(noKey.status()).isEqualTo(400);
        assertThat(noKey.code()).isEqualTo("VALIDATION_FAILED");

        Response declined = pay(customer, id, "DECLINED", "key-declined");
        assertThat(declined.status()).isEqualTo(422);
        assertThat(declined.code()).isEqualTo("PAYMENT_DECLINED");

        Response paid = pay(customer, id, "SUCCESS", "key-paid");
        assertThat(paid.status()).isEqualTo(200);
        assertThat(paid.body().path("reservation").path("status").asString()).isEqualTo("CONFIRMED");
        assertThat(paid.body().path("reservation").path("paid").asString()).isEqualTo("2000.00");
        Response replay = pay(customer, id, "SUCCESS", "key-paid");
        assertThat(replay.body().path("payment").path("id")).isEqualTo(paid.body().path("payment").path("id"));
        assertThat(get("/api/v1/reservations/" + id + "/payments", customer).body()).hasSize(2);

        Response mine = get("/api/v1/reservations?page=0&size=10", customer);
        assertThat(mine.body().path("content")).hasSize(1);
        assertThat(mine.body().path("totalElements").asInt()).isEqualTo(1);

        // Resepsiyon: giriş günü check-in, çıkış günü check-out.
        clock.set(Instant.parse("2027-03-10T09:00:00Z"));
        String receptionist = staff("resepsiyon", Role.RECEPTIONIST, hotel.id());
        Response daily = get("/api/v1/admin/reports/daily?hotelId=" + hotel.id() + "&date=" + checkIn,
                receptionist);
        assertThat(daily.body().path("arrivals")).hasSize(1);
        Response checkedIn = post("/api/v1/reservations/" + id + "/check-in", receptionist, null);
        assertThat(checkedIn.status()).isEqualTo(200);
        assertThat(checkedIn.text("status")).isEqualTo("CHECKED_IN");

        clock.set(Instant.parse("2027-03-12T08:00:00Z"));
        receptionist = login(email("resepsiyon"), PASSWORD);
        Response checkedOut = post("/api/v1/reservations/" + id + "/check-out", receptionist, null);
        assertThat(checkedOut.text("status")).isEqualTo("CHECKED_OUT");
        assertThat(checkedOut.text("actualCheckOutAt")).isEqualTo("2027-03-12T08:00:00Z");

        customer = login(email("musteri"), PASSWORD);
        Response finalState = get("/api/v1/reservations/" + id, customer);
        assertThat(finalState.text("status")).isEqualTo("CHECKED_OUT");
        assertThat(finalState.body().path("history")).hasSize(4);
    }

    @Test
    void customerCancelsAPendingReservationForFree() {
        String customer = registerCustomer("iptal");
        Response created = post("/api/v1/reservations", customer, Map.of("roomTypeId", standard.id(), "checkIn",
                MARCH_10.toString(), "checkOut", MARCH_10.plusDays(1).toString(), "guests", 1));

        Response cancelled = post("/api/v1/reservations/" + created.text("id") + "/cancel", customer,
                Map.of("reason", "Planlar değişti"));

        assertThat(cancelled.status()).isEqualTo(200);
        assertThat(cancelled.body().path("reservation").path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.text("fee")).isEqualTo("0.00");
    }

    @Test
    void profileCanBeReadAndUpdated() {
        String customer = registerCustomer("profil");

        Response me = get("/api/v1/me", customer);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.text("email")).isEqualTo(email("profil"));
        assertThat(me.body().path("roles").get(0).path("role").asString()).isEqualTo("CUSTOMER");

        Response updated = patch("/api/v1/me", customer, Map.of("fullName", "Yeni Ad", "phone", "0555 999 99 99"));
        assertThat(updated.text("fullName")).isEqualTo("Yeni Ad");

        Response refreshed = send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", email("profil"), "password", PASSWORD), Map.of());
        Response rotated = post("/api/v1/auth/refresh", null,
                Map.of("refreshToken", refreshed.text("refreshToken")));
        assertThat(rotated.status()).isEqualTo(200);
        assertThat(rotated.text("refreshToken")).isNotEqualTo(refreshed.text("refreshToken"));
        assertThat(post("/api/v1/auth/logout", null, Map.of("refreshToken", rotated.text("refreshToken")))
                .status()).isEqualTo(204);
    }

    private Response pay(String token, String reservationId, String scenario, String key) {
        return send(HttpMethod.POST, "/api/v1/reservations/" + reservationId + "/payments", token,
                Map.of("scenario", scenario), Map.of(ReservationController.IDEMPOTENCY_KEY, key));
    }
}
