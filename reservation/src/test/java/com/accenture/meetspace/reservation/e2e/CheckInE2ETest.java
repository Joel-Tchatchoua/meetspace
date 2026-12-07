package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DAVE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.TUESDAY;

@ReservationE2ETest
@DisplayName("POST /api/v1/reservations/{id}/check-in")
class CheckInE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAReservation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB, CAROL);
        fixtures.respond(BOB, planning, "ACCEPTED");
    }

    private RestTestClient.ResponseSpec checkIn(String username) {
        return fixtures.post(username, "/api/v1/reservations/{id}/check-in", null, planning);
    }

    @Nested
    @DisplayName("checks the meeting in")
    class ChecksTheMeetingIn {

        @Test
        @DisplayName("for the organizer, 10 minutes before the start")
        void forTheOrganizer10MinutesBeforeTheStart() {
            fixtures.moveTo(TUESDAY, "08:50");

            checkIn(ALICE)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.status").isEqualTo("CHECKED_IN")
                    .jsonPath("$.checkIn.checkedInBy").isEqualTo(fixtures.idOf(ALICE).toString())
                    .jsonPath("$.checkIn.checkedInAt").isEqualTo("2026-11-03T04:50:00Z");
        }

        @Test
        @DisplayName("for an accepted attendee, 15 minutes after the start")
        void forAnAcceptedAttendee15MinutesAfterTheStart() {
            fixtures.moveTo(TUESDAY, "09:15");

            checkIn(BOB)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.checkIn.checkedInBy").isEqualTo(fixtures.idOf(BOB).toString());
        }
    }

    @Nested
    @DisplayName("refuses")
    class Refuses {

        @Test
        @DisplayName("before the window opens")
        void beforeTheWindowOpens() {
            fixtures.moveTo(TUESDAY, "08:49");

            checkIn(ALICE)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("CHECK_IN_WINDOW_NOT_OPEN");
        }

        @Test
        @DisplayName("after the window closes")
        void afterTheWindowCloses() {
            fixtures.moveTo(TUESDAY, "09:16");

            checkIn(ALICE)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("CHECK_IN_WINDOW_CLOSED");
        }

        @Test
        @DisplayName("an attendee who did not accept, with 403")
        void anAttendeeWhoDidNotAccept() {
            fixtures.moveTo(TUESDAY, "09:00");

            checkIn(CAROL)
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("CHECK_IN_NOT_ALLOWED");
        }

        @Test
        @DisplayName("anyone else, with 404")
        void anyoneElse() {
            fixtures.moveTo(TUESDAY, "09:00");

            checkIn(DAVE)
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("a reservation already checked in")
        void aReservationAlreadyCheckedIn() {
            fixtures.moveTo(TUESDAY, "09:00");
            checkIn(ALICE).expectStatus().isOk();

            checkIn(BOB)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_CONFIRMED");
        }
    }
}
