package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommandHandler;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.events.ReservationCancelled;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.CHECK_IN_POLICY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Cancel reservation")
class CancelReservationTest {

    private final ReservationWorld world = new ReservationWorld();
    private final CancelReservationCommandHandler handler = new CancelReservationCommandHandler(world.reservations,
            world.eventPublisher, world.clock);

    private CancelReservationResponse cancelAsOrganizer(ReservationId id, UUID userId) {
        return handler.handle(new CancelReservationCommand(id, userId, false, "Plans changed"));
    }

    private void assertFailsWith(ReservationId id, UUID userId, boolean byAdministrator, String code) {
        var before = world.reservations.stored(id).orElse(null);
        assertThatThrownBy(() -> handler.handle(new CancelReservationCommand(id, userId, byAdministrator, null)))
                .hasFieldOrPropertyWithValue("code", code);
        assertThat(world.reservations.stored(id).orElse(null)).isEqualTo(before);
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Nested
    @DisplayName("command")
    class Command {

        @Test
        @DisplayName("keeps the reason without its surrounding blanks")
        void keepsTheReasonStripped() {
            var command = new CancelReservationCommand(ReservationId.generate(), UUID.randomUUID(), false,
                    "  Plans changed  ");

            assertThat(command.reason()).isEqualTo("Plans changed");
        }

        @Test
        @DisplayName("treats a blank reason as no reason")
        void treatsABlankReasonAsNoReason() {
            assertThat(new CancelReservationCommand(ReservationId.generate(), UUID.randomUUID(), false, "  ")
                    .reason()).isNull();
        }

        @Test
        @DisplayName("rejects a reason longer than the limit")
        void rejectsATooLongReason() {
            var tooLong = "x".repeat(Cancellation.REASON_MAX_LENGTH + 1);

            assertThatThrownBy(() -> new CancelReservationCommand(ReservationId.generate(), UUID.randomUUID(), false,
                    tooLong))
                    .isInstanceOf(InvalidCommandException.class)
                    .hasFieldOrPropertyWithValue("field", "reason");
        }
    }

    @Nested
    @DisplayName("succeeds")
    class Succeeds {

        @Test
        @DisplayName("for the organizer, tracing who cancelled and why, and announcing it")
        void forTheOrganizer() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            var response = cancelAsOrganizer(id, world.organizerId);

            assertThat(response).isEqualTo(new CancelReservationResponse(id.value(), true));
            var cancelled = world.stored(id);
            assertThat(cancelled.status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(cancelled.cancellation()).isEqualTo(new Cancellation(world.organizerId, "Plans changed"));
            assertThat(world.eventPublisher.published()).singleElement()
                    .isInstanceOfSatisfying(ReservationCancelled.class, event -> {
                        assertThat(event.reservationId()).isEqualTo(id.value());
                        assertThat(event.roomId()).isEqualTo(ReservationWorld.ROOM_ID);
                        assertThat(event.start()).isEqualTo(at(TUESDAY, "09:00"));
                        assertThat(event.end()).isEqualTo(at(TUESDAY, "10:00"));
                        assertThat(event.cancelledBy()).isEqualTo(world.organizerId);
                        assertThat(event.occurredOn()).isEqualTo(ReservationWorld.MONDAY_10_AM);
                    });
        }

        @Test
        @DisplayName("for an administrator, on a reservation they neither organize nor attend")
        void forAnAdministrator() {
            var id = world.book("09:00", "10:00", List.of());
            var administratorId = UUID.randomUUID();

            handler.handle(new CancelReservationCommand(id, administratorId, true, null));

            assertThat(world.stored(id).status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(world.stored(id).cancellation()).isEqualTo(new Cancellation(administratorId, null));
        }

        @Test
        @DisplayName("and frees the room for another booking")
        void andFreesTheRoom() {
            var id = world.book("09:00", "10:00", List.of());

            cancelAsOrganizer(id, world.organizerId);

            var other = world.book(world.jsmithId, ReservationWorld.ROOM_ID, TUESDAY, "09:00", "10:00", List.of(), 0);
            assertThat(world.stored(other).status()).isEqualTo(ReservationStatus.CONFIRMED);
        }
    }

    @Nested
    @DisplayName("fails")
    class Fails {

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for an unknown reservation")
        void forAnUnknownReservation() {
            assertFailsWith(ReservationId.generate(), world.organizerId, false, "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for a user who neither organizes nor is invited")
        void forAStranger() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            assertFailsWith(id, world.strangerId, false, "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("with NOT_ORGANIZER for an invitee")
        void forAnInvitee() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            assertFailsWith(id, world.jsmithId, false, "NOT_ORGANIZER");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED for a reservation already cancelled")
        void forACancelledReservation() {
            var id = world.book("09:00", "10:00", List.of());
            cancelAsOrganizer(id, world.organizerId);
            world.eventPublisher.clear();

            assertFailsWith(id, world.organizerId, false, "RESERVATION_NOT_CONFIRMED");
            assertFailsWith(id, UUID.randomUUID(), true, "RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("with RESERVATION_NOT_CONFIRMED for a reservation already checked in")
        void forACheckedInReservation() {
            var id = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "09:00"));
            new CheckInCommandHandler(world.reservations, CHECK_IN_POLICY, world.clock)
                    .handle(new CheckInCommand(id, world.organizerId));

            assertFailsWith(id, world.organizerId, false, "RESERVATION_NOT_CONFIRMED");
        }
    }
}
