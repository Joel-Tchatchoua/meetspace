package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.KESTREL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.PIGEON;

@ReservationE2ETest
@DisplayName("GET /api/v1/reservations")
class ListMyReservationsE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    @BeforeEach
    void givenReservations() {
        fixtures.reset();
        fixtures.booked(ALICE, KESTREL, "14:00", "15:00");
        var cancelled = fixtures.booked(ALICE, DODO, "11:00", "12:00");
        fixtures.booked(ALICE, DODO, "09:00", "10:00", BOB);
        fixtures.booked(BOB, PIGEON, "09:00", "10:00");
        fixtures.client().delete()
                .uri("/api/v1/reservations/{id}", cancelled)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(ALICE))
                .exchange()
                .expectStatus().isOk();
    }

    private RestTestClient.ResponseSpec list(String query) {
        return fixtures.client().get()
                .uri("/api/v1/reservations" + query)
                .header(HttpHeaders.AUTHORIZATION, fixtures.bearer(ALICE))
                .exchange();
    }

    @Nested
    @DisplayName("lists the reservations I organize")
    class ListsTheReservationsIOrganize {

        @Test
        @DisplayName("sorted by start, as summaries")
        void sortedByStartAsSummaries() {
            list("")
                    .expectStatus().isOk()
                    .expectHeader().contentType(MediaType.APPLICATION_JSON)
                    .expectBody()
                    .jsonPath("$.content[*].room.code").isEqualTo(List.of("R101", "R101", "R102"))
                    .jsonPath("$.content[*].status").isEqualTo(List.of("CONFIRMED", "CANCELLED", "CONFIRMED"))
                    .jsonPath("$.content[0].start.local").isEqualTo("2026-11-03T09:00:00")
                    .jsonPath("$.content[0].organizer.username").isEqualTo(ALICE)
                    .jsonPath("$.content[0].attendeeCount").isEqualTo(2)
                    .jsonPath("$.content[0].attendees").doesNotExist()
                    .jsonPath("$.page.totalElements").isEqualTo(3);
        }

        @Test
        @DisplayName("filtered by status")
        void filteredByStatus() {
            list("?status=CANCELLED")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.content[*].start.local").isEqualTo(List.of("2026-11-03T11:00:00"));
        }

        @Test
        @DisplayName("filtered by the period they overlap")
        void filteredByThePeriodTheyOverlap() {
            list("?from=2026-11-03T06:00:00Z&to=2026-11-03T08:00:00Z")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.content[*].start.local").isEqualTo(List.of("2026-11-03T11:00:00"));
        }

        @Test
        @DisplayName("one page at a time, in the requested order")
        void onePageAtATimeInTheRequestedOrder() {
            list("?sort=start,desc&size=2&page=1")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.content[*].start.local").isEqualTo(List.of("2026-11-03T09:00:00"))
                    .jsonPath("$.page.totalPages").isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("rejects")
    class Rejects {

        @Test
        @DisplayName("an unknown sort")
        void anUnknownSort() {
            list("?sort=organizer")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("sort");
        }

        @Test
        @DisplayName("a period that ends before it starts")
        void aPeriodThatEndsBeforeItStarts() {
            list("?from=2026-11-04T00:00:00Z&to=2026-11-03T00:00:00Z")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("to");
        }

        @Test
        @DisplayName("an instant that cannot be read")
        void anInstantThatCannotBeRead() {
            list("?from=yesterday")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("from");
        }

        @Test
        @DisplayName("an unknown status")
        void anUnknownStatus() {
            list("?status=LOST")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("status");
        }
    }
}
