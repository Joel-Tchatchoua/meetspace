package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInResponse;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.vo.CheckIn;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.CHECK_IN_POLICY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Check in")
class CheckInTest {

    private final ReservationWorld world = new ReservationWorld();
    private final CheckInCommandHandler handler = new CheckInCommandHandler(world.reservations, CHECK_IN_POLICY,
            world.clock);
    private ReservationId reservationId;

    @BeforeEach
    void givenAMeetingOnTuesdayAtNine() {
        reservationId = world.book("09:00", "10:00", List.of("jsmith", "akumar"));
        world.respond(reservationId, world.jsmithId, AttendeeResponse.ACCEPTED);
        world.respond(reservationId, world.akumarId, AttendeeResponse.DECLINED);
    }

    private void assertFailsWith(UUID userId, String code) {
        var before = world.stored(reservationId);
        assertThatThrownBy(() -> handler.handle(new CheckInCommand(reservationId, userId)))
                .hasFieldOrPropertyWithValue("code", code);
        assertThat(world.stored(reservationId)).isEqualTo(before);
    }

    @Nested
    @DisplayName("succeeds")
    class Succeeds {

        @ParameterizedTest(name = "at {0}")
        @ValueSource(strings = {"08:50", "09:00", "09:15"})
        @DisplayName("for the organizer, from 10 minutes before the start until 15 minutes after, tracing it")
        void forTheOrganizerWithinTheWindow(String time) {
            world.clock.moveTo(at(TUESDAY, time));

            var response = handler.handle(new CheckInCommand(reservationId, world.organizerId));

            assertThat(response).isEqualTo(new CheckInResponse(reservationId.value(), at(TUESDAY, time)));
            assertThat(world.stored(reservationId).status()).isEqualTo(ReservationStatus.CHECKED_IN);
            assertThat(world.stored(reservationId).checkIn())
                    .isEqualTo(new CheckIn(world.organizerId, at(TUESDAY, time)));
        }

        @Test
        @DisplayName("for an attendee who accepted")
        void forAnAttendeeWhoAccepted() {
            world.clock.moveTo(at(TUESDAY, "09:05"));

            handler.handle(new CheckInCommand(reservationId, world.jsmithId));

            assertThat(world.stored(reservationId).checkIn()).isEqualTo(new CheckIn(world.jsmithId,
                    at(TUESDAY, "09:05")));
        }
    }

    @Nested
    @DisplayName("fails")
    class Fails {

        @BeforeEach
        void duringTheMeeting() {
            world.clock.moveTo(at(TUESDAY, "09:05"));
        }

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for a user who neither organizes nor is invited")
        void forAStranger() {
            assertFailsWith(world.strangerId, "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with CHECK_IN_NOT_ALLOWED for an invitee who did not accept")
        void forAnInviteeWhoDidNotAccept() {
            assertFailsWith(world.akumarId, "CHECK_IN_NOT_ALLOWED");
        }

        @Test
        @DisplayName("with CHECK_IN_WINDOW_NOT_OPEN more than 10 minutes before the start")
        void tooEarly() {
            world.clock.moveTo(at(TUESDAY, "08:49"));

            assertFailsWith(world.organizerId, "CHECK_IN_WINDOW_NOT_OPEN");
        }

        @Test
        @DisplayName("with CHECK_IN_WINDOW_CLOSED more than 15 minutes after the start")
        void tooLate() {
            world.clock.moveTo(at(TUESDAY, "09:16"));

            assertFailsWith(world.organizerId, "CHECK_IN_WINDOW_CLOSED");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED once checked in")
        void onceCheckedIn() {
            handler.handle(new CheckInCommand(reservationId, world.organizerId));

            assertFailsWith(world.jsmithId, "RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED once cancelled")
        void onceCancelled() {
            world.clock.moveTo(at(TUESDAY, "08:00"));
            new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                    .handle(new CancelReservationCommand(reservationId, world.organizerId, false, null));
            world.clock.moveTo(at(TUESDAY, "09:05"));

            assertFailsWith(world.organizerId, "RESERVATION_NOT_CONFIRMED");
        }
    }
}
