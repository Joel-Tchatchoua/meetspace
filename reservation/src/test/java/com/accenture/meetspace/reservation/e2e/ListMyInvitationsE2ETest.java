package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.KESTREL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.PIGEON;

@ReservationE2ETest
@DisplayName("GET /api/v1/reservations/invitations")
class ListMyInvitationsE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;
    private UUID retro;

    @BeforeEach
    void givenInvitations() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
        retro = fixtures.booked(CAROL, KESTREL, "14:00", "15:00", BOB);
        fixtures.booked(ALICE, PIGEON, "11:00", "12:00", CAROL);
        fixtures.respond(BOB, retro, "DECLINED");
    }

    private RestTestClient.ResponseSpec invitations(String query) {
        return fixtures.client().get()
                .uri("/api/v1/reservations/invitations" + query)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(BOB))
                .exchange();
    }

    @Test
    @DisplayName("lists the reservations I am invited to, with my response")
    void listsTheReservationsIAmInvitedTo() {
        invitations("")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].reservation.id").isEqualTo(List.of(planning.toString(), retro.toString()))
                .jsonPath("$.content[*].reservation.organizer.username").isEqualTo(List.of(ALICE, CAROL))
                .jsonPath("$.content[*].myResponse").isEqualTo(List.of("INVITED", "DECLINED"))
                .jsonPath("$.page.totalElements").isEqualTo(2);
    }

    @Test
    @DisplayName("filtered by my response")
    void filteredByMyResponse() {
        invitations("?response=DECLINED")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].reservation.id").isEqualTo(List.of(retro.toString()));
    }
}
