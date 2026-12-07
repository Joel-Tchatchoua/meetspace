package com.accenture.meetspace.reservation.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.ALICE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.BOB;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.CAROL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DAVE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.DODO;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.KESTREL;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.MONDAY;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.PIGEON;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.RETIRED;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.SATURDAY;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.TUESDAY;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.UNDER_MAINTENANCE;
import static com.accenture.meetspace.reservation.e2e.ReservationFixtures.booking;
import static org.assertj.core.api.Assertions.assertThat;

@ReservationE2ETest
@DisplayName("POST /api/v1/reservations")
class BookReservationE2ETest {

    @Autowired
    ReservationFixtures fixtures;

    @BeforeEach
    void givenRoomsAndColleagues() {
        fixtures.reset();
    }

    private void rejected(Map<String, Object> body, HttpStatus status, String code) {
        fixtures.book(ALICE, body)
                .expectStatus().isEqualTo(status)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.code").isEqualTo(code)
                .jsonPath("$.service").isEqualTo("reservation")
                .jsonPath("$.timestamp").exists();
    }

    @Nested
    @DisplayName("books a room")
    class BooksARoom {

        @Test
        @DisplayName("returning 201, its location and the full reservation")
        void returning201ItsLocationAndTheFullReservation() {
            var body = booking(DODO, TUESDAY, "09:00", "10:00", BOB, CAROL);
            body.put("description", "Sprint 42");
            body.put("externalGuests", 1);

            var location = fixtures.book(ALICE, body)
                    .expectStatus().isCreated()
                    .expectHeader().contentType(MediaType.APPLICATION_JSON)
                    .expectBody()
                    .jsonPath("$.status").isEqualTo("CONFIRMED")
                    .jsonPath("$.title").isEqualTo("Sprint planning")
                    .jsonPath("$.description").isEqualTo("Sprint 42")
                    .jsonPath("$.room.id").isEqualTo(DODO.roomId().toString())
                    .jsonPath("$.room.code").isEqualTo("R101")
                    .jsonPath("$.room.name").isEqualTo("Dodo")
                    .jsonPath("$.site.name").isEqualTo("Ebène")
                    .jsonPath("$.site.timeZone").isEqualTo("Indian/Mauritius")
                    .jsonPath("$.start.utc").isEqualTo("2026-11-03T05:00:00Z")
                    .jsonPath("$.start.local").isEqualTo("2026-11-03T09:00:00")
                    .jsonPath("$.end.utc").isEqualTo("2026-11-03T06:00:00Z")
                    .jsonPath("$.end.local").isEqualTo("2026-11-03T10:00:00")
                    .jsonPath("$.organizer.userId").isEqualTo(fixtures.idOf(ALICE).toString())
                    .jsonPath("$.organizer.username").isEqualTo(ALICE)
                    .jsonPath("$.attendees[*].username").isEqualTo(List.of(BOB, CAROL))
                    .jsonPath("$.attendees[*].response").isEqualTo(List.of("INVITED", "INVITED"))
                    .jsonPath("$.externalGuests").isEqualTo(1)
                    .jsonPath("$.attendeeCount").isEqualTo(4)
                    .jsonPath("$.cancellation").isEmpty()
                    .jsonPath("$.checkIn").isEmpty()
                    .returnResult()
                    .getResponseHeaders()
                    .getLocation();

            assertThat(location).isNotNull();
            var id = UUID.fromString(location.getPath().substring(location.getPath().lastIndexOf('/') + 1));
            assertThat(location.getPath()).isEqualTo("/api/v1/reservations/" + id);
            assertThat(fixtures.outboxEventsOf(id)).containsExactly("reservation.created");
        }

        @Test
        @DisplayName("right after another meeting in the same room")
        void rightAfterAnotherMeetingInTheSameRoom() {
            fixtures.booked(BOB, DODO, "09:00", "10:00");

            fixtures.book(ALICE, booking(DODO, TUESDAY, "10:00", "11:00"))
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.start.local").isEqualTo("2026-11-03T10:00:00");
        }
    }

    @Nested
    @DisplayName("rejects an invalid request")
    class RejectsAnInvalidRequest {

        @Test
        @DisplayName("listing every missing field")
        void listingEveryMissingField() {
            fixtures.book(ALICE, Map.of())
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[*].field").value(List.class, fields -> assertThat(fields)
                            .containsExactlyInAnyOrder("roomId", "title", "date", "startTime", "endTime"));
        }

        @Test
        @DisplayName("with a negative number of external guests")
        void withANegativeNumberOfExternalGuests() {
            var body = booking(DODO, TUESDAY, "09:00", "10:00");
            body.put("externalGuests", -1);

            fixtures.book(ALICE, body)
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.errors[0].field").isEqualTo("externalGuests");
        }

        @Test
        @DisplayName("with a date that cannot be read")
        void withADateThatCannotBeRead() {
            var body = booking(DODO, TUESDAY, "09:00", "10:00");
            body.put("date", "03/11/2026");

            rejected(body, HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST");
        }
    }

    @Nested
    @DisplayName("checks the booking rules in order")
    class ChecksTheBookingRulesInOrder {

        @Test
        @DisplayName("1. the end is after the start")
        void theEndIsAfterTheStart() {
            fixtures.book(ALICE, booking(DODO, TUESDAY, "10:00", "09:00"))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("endTime");
        }

        @Test
        @DisplayName("2. the times are aligned on 15 minute slots")
        void theTimesAreAlignedOn15MinuteSlots() {
            fixtures.book(ALICE, booking(DODO, TUESDAY, "09:10", "10:00"))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("startTime");
        }

        @Test
        @DisplayName("3. the room exists")
        void theRoomExists() {
            var body = booking(DODO, TUESDAY, "09:00", "10:00");
            body.put("roomId", UUID.randomUUID());

            rejected(body, HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND");
        }

        @Test
        @DisplayName("3. the room service answers, otherwise 503")
        void theRoomServiceAnswers() {
            fixtures.roomServiceGoesDown();

            rejected(booking(DODO, TUESDAY, "09:00", "10:00"), HttpStatus.SERVICE_UNAVAILABLE,
                    "ROOM_SERVICE_UNAVAILABLE");
        }

        @Test
        @DisplayName("4. the meeting starts in the future, in the site's time zone")
        void theMeetingStartsInTheFuture() {
            rejected(booking(DODO, MONDAY, "09:45", "10:30"), HttpStatus.CONFLICT, "START_IN_PAST");
        }

        @Test
        @DisplayName("5. the duration is between 15 minutes and 4 hours")
        void theDurationIsBetween15MinutesAnd4Hours() {
            rejected(booking(DODO, TUESDAY, "09:00", "13:15"), HttpStatus.CONFLICT, "INVALID_DURATION");
        }

        @Test
        @DisplayName("6. the day is a working day")
        void theDayIsAWorkingDay() {
            rejected(booking(DODO, SATURDAY, "09:00", "10:00"), HttpStatus.CONFLICT, "NON_WORKING_DAY");
        }

        @Test
        @DisplayName("7. the meeting is within business hours")
        void theMeetingIsWithinBusinessHours() {
            rejected(booking(DODO, TUESDAY, "07:30", "08:30"), HttpStatus.CONFLICT, "OUTSIDE_BUSINESS_HOURS");
        }

        @Test
        @DisplayName("8. the room is active")
        void theRoomIsActive() {
            rejected(booking(UNDER_MAINTENANCE, TUESDAY, "09:00", "10:00"), HttpStatus.CONFLICT,
                    "ROOM_NOT_ACTIVE");
        }

        @Test
        @DisplayName("9. the attendees fit in the room")
        void theAttendeesFitInTheRoom() {
            var body = booking(DODO, TUESDAY, "09:00", "10:00", BOB);
            body.put("externalGuests", 3);

            rejected(body, HttpStatus.CONFLICT, "CAPACITY_EXCEEDED");
        }

        @Test
        @DisplayName("10. every invitee exists")
        void everyInviteeExists() {
            rejected(booking(DODO, TUESDAY, "09:00", "10:00", BOB, "ghost"), HttpStatus.NOT_FOUND,
                    "INVITEE_NOT_FOUND");
        }

        @Test
        @DisplayName("10. every invitee is active")
        void everyInviteeIsActive() {
            rejected(booking(DODO, TUESDAY, "09:00", "10:00", RETIRED), HttpStatus.CONFLICT, "INVITEE_INACTIVE");
        }

        @Test
        @DisplayName("10. the organizer does not invite themselves")
        void theOrganizerDoesNotInviteThemselves() {
            rejected(booking(DODO, TUESDAY, "09:00", "10:00", ALICE), HttpStatus.CONFLICT, "ORGANIZER_INVITED");
        }

        @Test
        @DisplayName("11. the room is free")
        void theRoomIsFree() {
            fixtures.booked(BOB, DODO, "09:30", "10:30");

            rejected(booking(DODO, TUESDAY, "09:00", "10:00"), HttpStatus.CONFLICT, "ROOM_SLOT_TAKEN");
        }

        @Test
        @DisplayName("12. the organizer is free")
        void theOrganizerIsFree() {
            fixtures.booked(ALICE, KESTREL, "09:30", "10:30");

            rejected(booking(DODO, TUESDAY, "09:00", "10:00"), HttpStatus.CONFLICT, "ORGANIZER_BUSY");
        }

        @Test
        @DisplayName("13. the organizer stays under the daily quota")
        void theOrganizerStaysUnderTheDailyQuota() {
            fixtures.booked(ALICE, DODO, "08:00", "09:00");
            fixtures.booked(ALICE, DODO, "09:00", "10:00");
            fixtures.booked(ALICE, KESTREL, "10:00", "11:00");
            fixtures.booked(ALICE, PIGEON, "11:00", "12:00");

            rejected(booking(DODO, TUESDAY, "14:00", "15:00"), HttpStatus.CONFLICT, "DAILY_QUOTA_EXCEEDED");
        }

        @Test
        @DisplayName("stopping at the first rule that fails")
        void stoppingAtTheFirstRuleThatFails() {
            var body = booking(UNDER_MAINTENANCE, SATURDAY, "07:00", "08:00", "ghost");

            rejected(body, HttpStatus.CONFLICT, "NON_WORKING_DAY");
        }
    }

    @Nested
    @DisplayName("under concurrency")
    class UnderConcurrency {

        @Test
        @DisplayName("lets exactly one of two simultaneous bookings of the same slot succeed")
        void letsExactlyOneOfTwoSimultaneousBookingsSucceed() throws Exception {
            var start = new CountDownLatch(1);
            Callable<HttpStatus> alice = () -> attempt(start, ALICE);
            Callable<HttpStatus> dave = () -> attempt(start, DAVE);

            try (var executor = Executors.newFixedThreadPool(2)) {
                var first = executor.submit(alice);
                var second = executor.submit(dave);
                start.countDown();

                assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.CONFLICT);
            }
            fixtures.client().get()
                    .uri("/api/v1/admin/reservations?roomId=" + DODO.roomId())
                    .header("Authorization", fixtures.bearer(ReservationFixtures.ADMIN))
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.page.totalElements").isEqualTo(1);
        }

        private HttpStatus attempt(CountDownLatch start, String organizer) throws InterruptedException {
            start.await();
            var status = fixtures.book(organizer, booking(DODO, TUESDAY, "09:00", "10:00"))
                    .returnResult(String.class)
                    .getStatus();
            return HttpStatus.valueOf(status.value());
        }
    }
}
