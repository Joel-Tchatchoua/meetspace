package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.Map;
import java.util.UUID;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ADMIN;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.TUESDAY;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.booking;
import static org.assertj.core.api.Assertions.assertThat;

@ReservationE2ETest
@DisplayName("DELETE /api/v1/reservations/{id}")
class CancelReservationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    private UUID planning;

    @BeforeEach
    void givenAReservation() {
        fixtures.reset();
        planning = fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
    }

    private RestTestClient.ResponseSpec cancel(String username, Object body) {
        var request = fixtures.client().method(HttpMethod.DELETE)
                .uri("/api/v1/reservations/{id}", planning)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(username));
        return body == null ? request.exchange()
                : request.contentType(MediaType.APPLICATION_JSON).body(body).exchange();
    }

    @Nested
    @DisplayName("cancels the reservation")
    class CancelsTheReservation {

        @Test
        @DisplayName("for its organizer, keeping the reason")
        void forItsOrganizerKeepingTheReason() {
            cancel(ALICE, Map.of("reason", "Moved online"))
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.status").isEqualTo("CANCELLED")
                    .jsonPath("$.cancellation.cancelledBy").isEqualTo(fixtures.idOf(ALICE).toString())
                    .jsonPath("$.cancellation.reason").isEqualTo("Moved online");

            assertThat(fixtures.outboxEventsOf(planning))
                    .containsExactly("reservation.created", "reservation.cancelled");
        }

        @Test
        @DisplayName("without a body")
        void withoutABody() {
            cancel(ALICE, null)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.status").isEqualTo("CANCELLED")
                    .jsonPath("$.cancellation.reason").isEmpty();
        }

        @Test
        @DisplayName("for an administrator who is not involved")
        void forAnAdministrator() {
            cancel(ADMIN, Map.of("reason", "Room needed for the board"))
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.cancellation.cancelledBy").isEqualTo(fixtures.idOf(ADMIN).toString());
        }

        @Test
        @DisplayName("freeing its slot")
        void freeingItsSlot() {
            cancel(ALICE, null).expectStatus().isOk();

            fixtures.book(CAROL, booking(DODO, TUESDAY, "09:00", "10:00")).expectStatus().isCreated();
        }
    }

    @Nested
    @DisplayName("refuses")
    class Refuses {

        @Test
        @DisplayName("an attendee, with 403")
        void anAttendee() {
            cancel(BOB, null)
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("NOT_ORGANIZER")
                    .jsonPath("$.service").isEqualTo("reservation");
        }

        @Test
        @DisplayName("anyone else, with 404")
        void anyoneElse() {
            cancel(CAROL, null)
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("a reservation already cancelled")
        void aReservationAlreadyCancelled() {
            cancel(ALICE, null).expectStatus().isOk();

            cancel(ALICE, null)
                    .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("a reason longer than 500 characters")
        void aReasonLongerThan500Characters() {
            cancel(ALICE, Map.of("reason", "x".repeat(501)))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("reason");
        }
    }
}
