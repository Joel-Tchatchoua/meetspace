package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

@ReservationE2ETest
@DisplayName("Reservation endpoints security")
class ReservationSecurityE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    @BeforeEach
    void givenColleagues() {
        fixtures.reset();
    }

    @ParameterizedTest(name = "{0} {1}")
    @DisplayName("require a token")
    @CsvSource({
            "POST, /api/v1/reservations",
            "GET, /api/v1/reservations",
            "GET, /api/v1/reservations/invitations",
            "GET, /api/v1/reservations/{id}",
            "PUT, /api/v1/reservations/{id}",
            "DELETE, /api/v1/reservations/{id}",
            "POST, /api/v1/reservations/{id}/transfer",
            "POST, /api/v1/reservations/{id}/check-in",
            "POST, /api/v1/reservations/{id}/attendees/me/response",
            "GET, /api/v1/admin/reservations"})
    void requireAToken(String method, String uri) {
        fixtures.client().method(HttpMethod.valueOf(method))
                .uri(uri, UUID.randomUUID())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHENTICATED");
    }

    static Stream<Arguments> personalEndpoints() {
        var booking = ReservationFixtures.booking(ReservationFixtures.DODO, ReservationFixtures.TUESDAY, "10:00",
                "11:00");
        return Stream.of(
                Arguments.of("POST", "/api/v1/reservations", booking),
                Arguments.of("GET", "/api/v1/reservations", null),
                Arguments.of("GET", "/api/v1/reservations/invitations", null),
                Arguments.of("GET", "/api/v1/reservations/{id}", null),
                Arguments.of("PUT", "/api/v1/reservations/{id}", booking),
                Arguments.of("DELETE", "/api/v1/reservations/{id}", null),
                Arguments.of("POST", "/api/v1/reservations/{id}/transfer",
                        Map.of("newOrganizerUsername", ReservationFixtures.BOB)),
                Arguments.of("POST", "/api/v1/reservations/{id}/check-in", null),
                Arguments.of("POST", "/api/v1/reservations/{id}/attendees/me/response",
                        Map.of("response", "ACCEPTED")),
                Arguments.of("GET", "/api/v1/admin/reservations", null));
    }

    @ParameterizedTest(name = "{0} {1}")
    @DisplayName("refuse a service token, which acts for no person")
    @MethodSource("personalEndpoints")
    void refuseAServiceToken(String method, String uri, Object body) {
        var request = fixtures.client().method(HttpMethod.valueOf(method))
                .uri(uri, UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, fixtures.serviceBearer("room-service"));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        request.exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
    }
}
