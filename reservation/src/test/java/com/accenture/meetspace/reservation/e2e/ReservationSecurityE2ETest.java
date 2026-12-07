package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import java.util.UUID;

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
}
