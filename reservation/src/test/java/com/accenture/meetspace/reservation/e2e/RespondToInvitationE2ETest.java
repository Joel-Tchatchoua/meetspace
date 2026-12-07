package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Map;
import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.TUESDAY;

@ReservationE2ETest
@DisplayName("POST /api/v1/reservations/{id}/attendees/me/response")
class RespondToInvitationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAnInvitation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
    }

    private RestTestClient.ResponseSpec respond(String username, Object response) {
        return fixtures.post(username, "/api/v1/reservations/{id}/attendees/me/response",
                Map.of("response", response), planning);
    }

    @Nested
    @DisplayName("records my response")
    class RecordsMyResponse {

        @Test
        @DisplayName("accepting")
        void accepting() {
            respond(BOB, "ACCEPTED")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.attendees[0].username").isEqualTo(BOB)
                    .jsonPath("$.attendees[0].response").isEqualTo("ACCEPTED");
        }

        @Test
        @DisplayName("declining after accepting")
        void decliningAfterAccepting() {
            respond(BOB, "ACCEPTED").expectStatus().isOk();

            respond(BOB, "DECLINED")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.attendees[0].response").isEqualTo("DECLINED");
        }
    }

    @Nested
    @DisplayName("refuses")
    class Refuses {

        @Test
        @DisplayName("the organizer, with 403")
        void theOrganizer() {
            respond(ALICE, "ACCEPTED")
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("NOT_INVITEE");
        }

        @Test
        @DisplayName("anyone else, with 404")
        void anyoneElse() {
            respond(CAROL, "ACCEPTED")
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("a meeting that ended")
        void aMeetingThatEnded() {
            fixtures.moveTo(TUESDAY, "10:00");

            respond(BOB, "ACCEPTED")
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_ENDED");
        }

        @Test
        @DisplayName("INVITED as a response")
        void invitedAsAResponse() {
            respond(BOB, "INVITED")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("response");
        }

        @Test
        @DisplayName("an unknown response")
        void anUnknownResponse() {
            respond(BOB, "MAYBE")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("MALFORMED_REQUEST");
        }
    }
}
