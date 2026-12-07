package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.KESTREL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.RETIRED;
import static org.assertj.core.api.Assertions.assertThat;

@ReservationE2ETest
@DisplayName("POST /api/v1/reservations/{id}/transfer")
class TransferReservationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAReservation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
    }

    private RestTestClient.ResponseSpec transfer(String username, String newOrganizer) {
        return fixtures.post(username, "/api/v1/reservations/{id}/transfer",
                Map.of("newOrganizerUsername", newOrganizer), planning);
    }

    @Nested
    @DisplayName("hands the reservation over")
    class HandsTheReservationOver {

        @Test
        @DisplayName("to an attendee, the previous organizer becoming an accepted attendee")
        void toAnAttendee() {
            transfer(ALICE, BOB)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.organizer.username").isEqualTo(BOB)
                    .jsonPath("$.attendees[*].username").isEqualTo(List.of(ALICE))
                    .jsonPath("$.attendees[*].response").isEqualTo(List.of("ACCEPTED"))
                    .jsonPath("$.attendeeCount").isEqualTo(2);

            assertThat(fixtures.outboxEventsOf(planning))
                    .containsExactly("reservation.created", "reservation.transferred");
        }

        @Test
        @DisplayName("to a colleague who was not invited")
        void toAColleagueWhoWasNotInvited() {
            transfer(ALICE, CAROL)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.organizer.username").isEqualTo(CAROL)
                    .jsonPath("$.attendees[*].username").value(List.class,
                            usernames -> assertThat(usernames).containsExactlyInAnyOrder(ALICE, BOB));
        }
    }

    @Nested
    @DisplayName("refuses")
    class Refuses {

        @Test
        @DisplayName("an attendee, with 403")
        void anAttendee() {
            transfer(BOB, CAROL)
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("NOT_ORGANIZER");
        }

        @Test
        @DisplayName("a transfer to oneself")
        void aTransferToOneself() {
            transfer(ALICE, ALICE)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("TRANSFER_TO_SELF");
        }

        @Test
        @DisplayName("an unknown new organizer, with 404")
        void anUnknownNewOrganizer() {
            transfer(ALICE, "ghost")
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("an inactive new organizer")
        void anInactiveNewOrganizer() {
            transfer(ALICE, RETIRED)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("USER_INACTIVE");
        }

        @Test
        @DisplayName("a new organizer who is busy at that time")
        void aNewOrganizerWhoIsBusy() {
            fixtures.booked(CAROL, KESTREL, "09:30", "10:30");

            transfer(ALICE, CAROL)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("NEW_ORGANIZER_BUSY");
        }

        @Test
        @DisplayName("a request without new organizer")
        void aRequestWithoutNewOrganizer() {
            fixtures.post(ALICE, "/api/v1/reservations/{id}/transfer", Map.of(), planning)
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("newOrganizerUsername");
        }
    }
}
