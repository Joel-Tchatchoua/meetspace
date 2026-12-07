package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationResponse;
import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Respond to an invitation")
class RespondToInvitationTest {

    private final ReservationWorld world = new ReservationWorld();
    private final RespondToInvitationCommandHandler handler = new RespondToInvitationCommandHandler(
            world.reservations, world.clock);
    private ReservationId reservationId;

    @BeforeEach
    void givenJsmithIsInvited() {
        reservationId = world.book("09:00", "10:00", List.of("jsmith"));
    }

    private void assertFailsWith(UUID userId, String code) {
        var before = world.stored(reservationId);
        assertThatThrownBy(() -> handler.handle(new RespondToInvitationCommand(reservationId, userId,
                AttendeeResponse.ACCEPTED)))
                .hasFieldOrPropertyWithValue("code", code);
        assertThat(world.stored(reservationId)).isEqualTo(before);
    }

    @Nested
    @DisplayName("command is rejected")
    class CommandIsRejected {

        @Test
        @DisplayName("without a response")
        void withoutAResponse() {
            assertThatThrownBy(() -> new RespondToInvitationCommand(reservationId, UUID.randomUUID(), null))
                    .isInstanceOf(InvalidCommandException.class)
                    .hasFieldOrPropertyWithValue("field", "response");
        }

        @Test
        @DisplayName("with INVITED, which is not an answer")
        void withInvited() {
            assertThatThrownBy(() -> new RespondToInvitationCommand(reservationId, UUID.randomUUID(),
                    AttendeeResponse.INVITED))
                    .isInstanceOf(InvalidCommandException.class)
                    .hasFieldOrPropertyWithValue("field", "response");
        }
    }

    @Nested
    @DisplayName("succeeds")
    class Succeeds {

        @Test
        @DisplayName("accepting the invitation")
        void accepting() {
            var response = handler.handle(new RespondToInvitationCommand(reservationId, world.jsmithId,
                    AttendeeResponse.ACCEPTED));

            assertThat(response).isEqualTo(new RespondToInvitationResponse(reservationId.value(),
                    AttendeeResponse.ACCEPTED));
            assertThat(world.stored(reservationId).attendees())
                    .extracting(Attendee.Snapshot::userId, Attendee.Snapshot::response)
                    .containsExactly(tuple(world.jsmithId, AttendeeResponse.ACCEPTED));
        }

        @Test
        @DisplayName("changing their mind afterwards")
        void changingTheirMind() {
            world.respond(reservationId, world.jsmithId, AttendeeResponse.ACCEPTED);

            handler.handle(new RespondToInvitationCommand(reservationId, world.jsmithId, AttendeeResponse.DECLINED));

            assertThat(world.stored(reservationId).attendees())
                    .extracting(Attendee.Snapshot::response)
                    .containsExactly(AttendeeResponse.DECLINED);
        }
    }

    @Nested
    @DisplayName("fails")
    class Fails {

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for a user who neither organizes nor is invited")
        void forAStranger() {
            assertFailsWith(world.strangerId, "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with NOT_INVITEE for the organizer")
        void forTheOrganizer() {
            assertFailsWith(world.organizerId, "NOT_INVITEE");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED once cancelled")
        void onceCancelled() {
            new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                    .handle(new CancelReservationCommand(reservationId, world.organizerId, false, null));

            assertFailsWith(world.jsmithId, "RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("with RESERVATION_ENDED once the meeting is over")
        void onceTheMeetingIsOver() {
            world.clock.moveTo(at(TUESDAY, "10:00"));

            assertFailsWith(world.jsmithId, "RESERVATION_ENDED");
        }
    }
}
