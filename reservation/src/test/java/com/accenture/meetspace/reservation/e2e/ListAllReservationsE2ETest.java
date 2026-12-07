package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ADMIN;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.EBENE_ID;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.KESTREL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.PIGEON;
import static org.assertj.core.api.Assertions.assertThat;

@ReservationE2ETest
@DisplayName("GET /api/v1/admin/reservations")
class ListAllReservationsE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    @BeforeEach
    void givenReservations() {
        fixtures.reset();
        fixtures.booked(ALICE, DODO, "09:00", "10:00");
        fixtures.booked(BOB, KESTREL, "09:00", "10:00");
        fixtures.booked(CAROL, PIGEON, "09:00", "10:00");
    }

    private RestTestClient.ResponseSpec list(String username, String query) {
        return fixtures.client().get()
                .uri("/api/v1/admin/reservations" + query)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(username))
                .exchange();
    }

    @Test
    @DisplayName("lists every reservation")
    void listsEveryReservation() {
        list(ADMIN, "?sort=title&sort=start")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].organizer.username").value(List.class,
                        organizers -> assertThat(organizers).containsExactlyInAnyOrder(ALICE, BOB, CAROL))
                .jsonPath("$.page.totalElements").isEqualTo(3);
    }

    @Test
    @DisplayName("filtered by site")
    void filteredBySite() {
        list(ADMIN, "?siteId=" + EBENE_ID)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].room.code").value(List.class,
                        codes -> assertThat(codes).containsExactlyInAnyOrder("R101", "R102"));
    }

    @Test
    @DisplayName("filtered by room")
    void filteredByRoom() {
        list(ADMIN, "?roomId=" + PIGEON.roomId())
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].organizer.username").isEqualTo(List.of(CAROL));
    }

    @Test
    @DisplayName("refuses an employee with 403")
    void refusesAnEmployee() {
        list(ALICE, "")
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
    }
}
