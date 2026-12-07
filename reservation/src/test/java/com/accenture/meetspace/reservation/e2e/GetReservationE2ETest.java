package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ADMIN;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;

@ReservationE2ETest
@DisplayName("GET /api/v1/reservations/{id}")
class GetReservationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAReservation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
    }

    private RestTestClient.ResponseSpec get(String username, Object id) {
        return fixtures.client().get()
                .uri("/api/v1/reservations/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(username))
                .exchange();
    }

    @Nested
    @DisplayName("returns the reservation")
    class ReturnsTheReservation {

        @Test
        @DisplayName("to its organizer")
        void toItsOrganizer() {
            get(ALICE, planning)
                    .expectStatus().isOk()
                    .expectHeader().contentType(MediaType.APPLICATION_JSON)
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(planning.toString())
                    .jsonPath("$.organizer.username").isEqualTo(ALICE)
                    .jsonPath("$.attendees[0].username").isEqualTo(BOB)
                    .jsonPath("$.attendees[0].response").isEqualTo("INVITED")
                    .jsonPath("$.attendeeCount").isEqualTo(2);
        }

        @Test
        @DisplayName("to an attendee")
        void toAnAttendee() {
            get(BOB, planning)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(planning.toString());
        }

        @Test
        @DisplayName("to an administrator")
        void toAnAdministrator() {
            get(ADMIN, planning)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(planning.toString());
        }
    }

    @Nested
    @DisplayName("answers 404")
    class Answers404 {

        @Test
        @DisplayName("to anyone else, without disclosing the reservation")
        void toAnyoneElse() {
            get(CAROL, planning)
                    .expectStatus().isNotFound()
                    .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND")
                    .jsonPath("$.service").isEqualTo("reservation");
        }

        @Test
        @DisplayName("for an unknown reservation")
        void forAnUnknownReservation() {
            get(ALICE, UUID.randomUUID())
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND");
        }
    }

    @Test
    @DisplayName("answers 400 for an id that is not a UUID")
    void answers400ForAnIdThatIsNotAUuid() {
        get(ALICE, "not-a-uuid")
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                .jsonPath("$.errors[0].field").isEqualTo("id");
    }
}
