package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.TUESDAY;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.booking;
import static org.assertj.core.api.Assertions.assertThat;

@ReservationE2ETest
@DisplayName("PUT /api/v1/reservations/{id}")
class RescheduleReservationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAReservation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
    }

    private static Map<String, Object> schedule(String start, String end, String... invitees) {
        var body = booking(DODO, TUESDAY, start, end, invitees);
        body.remove("roomId");
        body.put("title", "Sprint review");
        return body;
    }

    private RestTestClient.ResponseSpec reschedule(String username, Object id, Map<String, Object> body) {
        return fixtures.client().put()
                .uri("/api/v1/reservations/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(username))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    @Nested
    @DisplayName("reschedules the reservation")
    class ReschedulesTheReservation {

        @Test
        @DisplayName("returning 200 and the reservation with its new slot, title and invitees")
        void returning200AndTheReservationWithItsNewSlot() {
            reschedule(ALICE, planning, schedule("10:30", "11:30", CAROL))
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.title").isEqualTo("Sprint review")
                    .jsonPath("$.room.id").isEqualTo(DODO.roomId().toString())
                    .jsonPath("$.start.local").isEqualTo("2026-11-03T10:30:00")
                    .jsonPath("$.end.local").isEqualTo("2026-11-03T11:30:00")
                    .jsonPath("$.attendees[*].username").isEqualTo(List.of(CAROL));

            assertThat(fixtures.outboxEventsOf(planning))
                    .containsExactly("reservation.created", "reservation.rescheduled");
        }

        @Test
        @DisplayName("freeing its previous slot for other bookings")
        void freeingItsPreviousSlot() {
            reschedule(ALICE, planning, schedule("10:30", "11:30")).expectStatus().isOk();

            fixtures.book(BOB, booking(DODO, TUESDAY, "09:00", "10:00")).expectStatus().isCreated();
        }

        @Test
        @DisplayName("overlapping its own previous slot")
        void overlappingItsOwnPreviousSlot() {
            reschedule(ALICE, planning, schedule("09:30", "10:30"))
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.start.local").isEqualTo("2026-11-03T09:30:00");
        }
    }

    @Nested
    @DisplayName("refuses")
    class Refuses {

        @Test
        @DisplayName("an attendee who is not the organizer, with 403")
        void anAttendeeWhoIsNotTheOrganizer() {
            reschedule(BOB, planning, schedule("10:30", "11:30"))
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("NOT_ORGANIZER");
        }

        @Test
        @DisplayName("anyone else, with 404")
        void anyoneElse() {
            reschedule(CAROL, planning, schedule("10:30", "11:30"))
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("a reservation that already started")
        void aReservationThatAlreadyStarted() {
            fixtures.moveTo(TUESDAY, "09:00");

            reschedule(ALICE, planning, schedule("10:30", "11:30"))
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_ALREADY_STARTED");
        }

        @Test
        @DisplayName("a slot taken by another reservation")
        void aSlotTakenByAnotherReservation() {
            fixtures.booked(CAROL, DODO, "11:00", "12:00");

            reschedule(ALICE, planning, schedule("10:30", "11:30"))
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ROOM_SLOT_TAKEN");
        }

        @Test
        @DisplayName("a cancelled reservation")
        void aCancelledReservation() {
            fixtures.client().delete()
                    .uri("/api/v1/reservations/{id}", planning)
                    .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(ALICE))
                    .exchange()
                    .expectStatus().isOk();

            reschedule(ALICE, planning, schedule("10:30", "11:30"))
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("a request without title")
        void aRequestWithoutTitle() {
            var body = schedule("10:30", "11:30");
            body.remove("title");

            reschedule(ALICE, planning, body)
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("title");
        }

        @Test
        @DisplayName("while the room service is down, with 503")
        void whileTheRoomServiceIsDown() {
            fixtures.roomServiceGoesDown();

            reschedule(ALICE, planning, schedule("10:30", "11:30"))
                    .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ROOM_SERVICE_UNAVAILABLE");
        }
    }
}
