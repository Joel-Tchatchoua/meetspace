package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationResponse;
import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.events.ReservationRescheduled;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.OTHER_ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.WEDNESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Reschedule reservation")
class RescheduleReservationTest {

    private final ReservationWorld world = new ReservationWorld();
    private final RescheduleReservationCommandHandler handler = new RescheduleReservationCommandHandler(
            world.reservations, world.roomCatalog, world.inviteeResolver, world.availabilityLookup,
            world.eventPublisher, ReservationWorld.POLICY, world.clock);

    private static RescheduleReservationCommand command(ReservationId id, UUID userId, String title, LocalDate date,
                                                        String start, String end, List<String> invitees,
                                                        int externalGuests) {
        return new RescheduleReservationCommand(id, userId, title, "Sprint 42", date, LocalTime.parse(start),
                LocalTime.parse(end), invitees, externalGuests);
    }

    private RescheduleReservationCommand moveTo(ReservationId id, LocalDate date, String start, String end) {
        return command(id, world.organizerId, "Sprint planning", date, start, end, List.of("jsmith"), 0);
    }

    private void assertFailsWith(RescheduleReservationCommand command, String code) {
        var before = world.reservations.stored(command.reservationId()).orElse(null);
        assertThatThrownBy(() -> handler.handle(command)).hasFieldOrPropertyWithValue("code", code);
        assertThat(world.reservations.stored(command.reservationId()).orElse(null)).isEqualTo(before);
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Nested
    @DisplayName("command is rejected")
    class CommandIsRejected {

        @ParameterizedTest(name = "from {0} to {1} on {2}")
        @CsvSource({"10:00, 09:00, endTime", "09:00, 09:00, endTime", "09:10, 10:00, startTime",
                "09:00, 10:05, endTime"})
        @DisplayName("when the end is not after the start (rule 1) or a time is not on a 15 minute slot (rule 2)")
        void whenTheTimesAreInvalid(String start, String end, String field) {
            assertThatThrownBy(() -> command(ReservationId.generate(), UUID.randomUUID(), "Sync", TUESDAY, start,
                    end, List.of(), 0))
                    .isInstanceOf(InvalidCommandException.class)
                    .hasFieldOrPropertyWithValue("field", field);
        }

        @Test
        @DisplayName("when the title is blank")
        void whenTheTitleIsBlank() {
            assertThatThrownBy(() -> command(ReservationId.generate(), UUID.randomUUID(), " ", TUESDAY, "09:00",
                    "10:00", List.of(), 0))
                    .isInstanceOf(InvalidCommandException.class)
                    .hasFieldOrPropertyWithValue("field", "title");
        }
    }

    @Nested
    @DisplayName("succeeds")
    class Succeeds {

        @Test
        @DisplayName("moving the meeting and announcing its new slot")
        void movingTheMeeting() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            var response = handler.handle(moveTo(id, WEDNESDAY, "14:00", "15:30"));

            assertThat(response).isEqualTo(new RescheduleReservationResponse(id.value(), true));
            assertThat(world.stored(id).slot()).isEqualTo(new TimeSlot(at(WEDNESDAY, "14:00"), at(WEDNESDAY, "15:30")));
            assertThat(world.eventPublisher.published()).singleElement()
                    .isInstanceOfSatisfying(ReservationRescheduled.class, event -> {
                        assertThat(event.reservationId()).isEqualTo(id.value());
                        assertThat(event.roomId()).isEqualTo(ROOM_ID);
                        assertThat(event.start()).isEqualTo(at(WEDNESDAY, "14:00"));
                        assertThat(event.end()).isEqualTo(at(WEDNESDAY, "15:30"));
                    });
        }

        @Test
        @DisplayName("onto a slot overlapping its own current slot")
        void ontoASlotOverlappingItsOwnSlot() {
            var id = world.book("09:00", "10:00", List.of());

            handler.handle(moveTo(id, TUESDAY, "09:30", "10:30"));

            assertThat(world.stored(id).slot()).isEqualTo(new TimeSlot(at(TUESDAY, "09:30"), at(TUESDAY, "10:30")));
        }

        @Test
        @DisplayName("freeing its former slot for another booking")
        void freeingItsFormerSlot() {
            var id = world.book("09:00", "10:00", List.of());
            handler.handle(moveTo(id, WEDNESDAY, "09:00", "10:00"));

            var other = world.book(world.akumarId, ROOM_ID, TUESDAY, "09:00", "10:00", List.of(), 0);

            assertThat(world.reservations.stored(other)).isPresent();
        }

        @Test
        @DisplayName("asking invitees to answer again when the slot changes")
        void askingInviteesToAnswerAgainWhenTheSlotChanges() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));
            world.respond(id, world.jsmithId, AttendeeResponse.ACCEPTED);

            handler.handle(moveTo(id, TUESDAY, "11:00", "12:00"));

            assertThat(world.stored(id).attendees()).extracting(Attendee.Snapshot::userId, Attendee.Snapshot::response)
                    .containsExactly(tuple(world.jsmithId, AttendeeResponse.INVITED));
        }

        @Test
        @DisplayName("keeping answers and announcing nothing when only the title and invitees change")
        void keepingAnswersWhenOnlyTheDetailsChange() {
            var id = world.book("09:00", "10:00", List.of("jsmith", "akumar"));
            world.respond(id, world.jsmithId, AttendeeResponse.ACCEPTED);

            handler.handle(command(id, world.organizerId, "Retrospective", TUESDAY, "09:00", "10:00",
                    List.of("jsmith"), 2));

            var updated = world.stored(id);
            assertThat(updated.title()).isEqualTo("Retrospective");
            assertThat(updated.externalGuests()).isEqualTo(2);
            assertThat(updated.attendees()).extracting(Attendee.Snapshot::userId, Attendee.Snapshot::response)
                    .containsExactly(tuple(world.jsmithId, AttendeeResponse.ACCEPTED));
            assertThat(world.eventPublisher.published()).isEmpty();
        }

        @Test
        @DisplayName("within the daily quota, the reservation itself not counting twice")
        void withinTheDailyQuota() {
            for (var hour = 8; hour <= 10; hour++) {
                world.book(world.organizerId, OTHER_ROOM_ID, TUESDAY, "%02d:00".formatted(hour),
                        "%02d:30".formatted(hour), List.of(), 0);
            }
            var id = world.book("14:00", "15:00", List.of());

            handler.handle(moveTo(id, TUESDAY, "16:00", "17:00"));

            assertThat(world.stored(id).slot().start()).isEqualTo(at(TUESDAY, "16:00"));
        }
    }

    @Nested
    @DisplayName("fails")
    class Fails {

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for an unknown reservation")
        void forAnUnknownReservation() {
            assertFailsWith(moveTo(ReservationId.generate(), WEDNESDAY, "09:00", "10:00"), "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for a user who neither organizes nor is invited")
        void forAStranger() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(command(id, world.strangerId, "Sync", WEDNESDAY, "09:00", "10:00", List.of(), 0),
                    "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with NOT_ORGANIZER for an invitee")
        void forAnInvitee() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            assertFailsWith(command(id, world.jsmithId, "Sync", WEDNESDAY, "09:00", "10:00", List.of(), 0),
                    "NOT_ORGANIZER");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED once cancelled")
        void onceCancelled() {
            var id = world.book("09:00", "10:00", List.of());
            new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                    .handle(new CancelReservationCommand(id, world.organizerId, false, null));
            world.eventPublisher.clear();

            assertFailsWith(moveTo(id, WEDNESDAY, "09:00", "10:00"), "RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("with RESERVATION_ALREADY_STARTED once the meeting has started")
        void onceStarted() {
            var id = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "09:00"));

            assertFailsWith(moveTo(id, WEDNESDAY, "09:00", "10:00"), "RESERVATION_ALREADY_STARTED");
        }

        @Test
        @DisplayName("with ROOM_NOT_FOUND when the room no longer exists (rule 3)")
        void whenTheRoomNoLongerExists() {
            var id = world.book("09:00", "10:00", List.of());
            world.roomCatalog.remove(ROOM_ID);

            assertFailsWith(moveTo(id, WEDNESDAY, "09:00", "10:00"), "ROOM_NOT_FOUND");
        }

        @Test
        @DisplayName("with ROOM_SERVICE_UNAVAILABLE when the room service is down (rule 3)")
        void whenTheRoomServiceIsDown() {
            var id = world.book("09:00", "10:00", List.of());
            world.roomCatalog.goDown();

            assertFailsWith(moveTo(id, WEDNESDAY, "09:00", "10:00"), "ROOM_SERVICE_UNAVAILABLE");
        }

        @Test
        @DisplayName("with START_IN_PAST when moved before now (rule 4)")
        void whenMovedBeforeNow() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(moveTo(id, LocalDate.of(2026, 11, 2), "09:00", "10:00"), "START_IN_PAST");
        }

        @Test
        @DisplayName("with INVALID_DURATION when longer than the maximum (rule 5)")
        void whenTooLong() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(moveTo(id, WEDNESDAY, "08:00", "12:15"), "INVALID_DURATION");
        }

        @Test
        @DisplayName("with NON_WORKING_DAY when moved to a Saturday (rule 6)")
        void whenMovedToASaturday() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(moveTo(id, LocalDate.of(2026, 11, 7), "09:00", "10:00"), "NON_WORKING_DAY");
        }

        @Test
        @DisplayName("with OUTSIDE_BUSINESS_HOURS when moved after closing time (rule 7)")
        void whenMovedAfterClosingTime() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(moveTo(id, WEDNESDAY, "18:30", "19:15"), "OUTSIDE_BUSINESS_HOURS");
        }

        @Test
        @DisplayName("with ROOM_NOT_ACTIVE when the room went into maintenance (rule 8)")
        void whenTheRoomIsNotActive() {
            var id = world.book("09:00", "10:00", List.of());
            world.roomCatalog.add(ReservationWorld.room(ROOM_ID, 8, false));

            assertFailsWith(moveTo(id, WEDNESDAY, "09:00", "10:00"), "ROOM_NOT_ACTIVE");
        }

        @Test
        @DisplayName("with CAPACITY_EXCEEDED when the new attendees do not fit (rule 9)")
        void whenTheAttendeesDoNotFit() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(command(id, world.organizerId, "Sync", WEDNESDAY, "09:00", "10:00", List.of("jsmith"), 7),
                    "CAPACITY_EXCEEDED");
        }

        @ParameterizedTest(name = "{1} when inviting {0}")
        @CsvSource({"ghost, INVITEE_NOT_FOUND", "retired, INVITEE_INACTIVE", "organizer, ORGANIZER_INVITED"})
        @DisplayName("when an invitee is invalid (rule 10)")
        void whenAnInviteeIsInvalid(String invitee, String code) {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(command(id, world.organizerId, "Sync", WEDNESDAY, "09:00", "10:00", List.of(invitee), 0),
                    code);
        }

        @Test
        @DisplayName("with ROOM_SLOT_TAKEN when another reservation holds the room (rule 11)")
        void whenTheRoomIsTaken() {
            var id = world.book("09:00", "10:00", List.of());
            world.book(world.akumarId, ROOM_ID, WEDNESDAY, "09:00", "10:00", List.of(), 0);

            assertFailsWith(moveTo(id, WEDNESDAY, "09:30", "10:30"), "ROOM_SLOT_TAKEN");
        }

        @Test
        @DisplayName("with ORGANIZER_BUSY when the organizer has another meeting (rule 12)")
        void whenTheOrganizerIsBusy() {
            var id = world.book("09:00", "10:00", List.of());
            world.book(world.organizerId, OTHER_ROOM_ID, WEDNESDAY, "09:00", "10:00", List.of(), 0);

            assertFailsWith(moveTo(id, WEDNESDAY, "09:30", "10:30"), "ORGANIZER_BUSY");
        }

        @Test
        @DisplayName("with DAILY_QUOTA_EXCEEDED when moved to a day already full (rule 13)")
        void whenMovedToAFullDay() {
            var id = world.book("09:00", "10:00", List.of());
            for (var hour = 8; hour <= 11; hour++) {
                world.book(world.organizerId, OTHER_ROOM_ID, WEDNESDAY, "%02d:00".formatted(hour),
                        "%02d:30".formatted(hour), List.of(), 0);
            }

            assertFailsWith(moveTo(id, WEDNESDAY, "14:00", "15:00"), "DAILY_QUOTA_EXCEEDED");
        }

        @Test
        @DisplayName("checking who asks before anything else, then the status, then the start")
        void checkingInOrder() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));
            world.clock.moveTo(at(TUESDAY, "09:00"));

            assertFailsWith(command(id, world.jsmithId, "Sync", LocalDate.of(2026, 11, 7), "09:00", "10:00",
                    List.of(), 0), "NOT_ORGANIZER");
            assertFailsWith(moveTo(id, LocalDate.of(2026, 11, 7), "09:00", "10:00"), "RESERVATION_ALREADY_STARTED");
        }
    }
}
