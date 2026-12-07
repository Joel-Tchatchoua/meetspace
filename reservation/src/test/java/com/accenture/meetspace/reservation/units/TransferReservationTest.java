package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationResponse;
import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.events.ReservationTransferred;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.OTHER_ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Transfer reservation")
class TransferReservationTest {

    private final ReservationWorld world = new ReservationWorld();
    private final TransferReservationCommandHandler handler = new TransferReservationCommandHandler(
            world.reservations, world.roomCatalog, world.inviteeResolver, world.availabilityLookup,
            world.eventPublisher, ReservationWorld.POLICY, world.clock);

    private void assertFailsWith(ReservationId id, UUID userId, String newOrganizer, String code) {
        var before = world.reservations.stored(id).orElse(null);
        assertThatThrownBy(() -> handler.handle(new TransferReservationCommand(id, userId, newOrganizer)))
                .hasFieldOrPropertyWithValue("code", code);
        assertThat(world.reservations.stored(id).orElse(null)).isEqualTo(before);
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    private void assertFailsWith(ReservationId id, String newOrganizer, String code) {
        assertFailsWith(id, world.organizerId, newOrganizer, code);
    }

    @Test
    @DisplayName("command is rejected without a new organizer")
    void commandIsRejectedWithoutANewOrganizer() {
        assertThatThrownBy(() -> new TransferReservationCommand(ReservationId.generate(), UUID.randomUUID(), " "))
                .isInstanceOf(InvalidCommandException.class)
                .hasFieldOrPropertyWithValue("field", "newOrganizerUsername");
    }

    @Nested
    @DisplayName("succeeds")
    class Succeeds {

        @Test
        @DisplayName("making the previous organizer an accepted attendee, and announcing it")
        void makingThePreviousOrganizerAnAcceptedAttendee() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            var response = handler.handle(new TransferReservationCommand(id, world.organizerId, "akumar"));

            assertThat(response).isEqualTo(new TransferReservationResponse(id.value(), world.akumarId));
            var transferred = world.stored(id);
            assertThat(transferred.organizerId()).isEqualTo(world.akumarId);
            assertThat(transferred.attendees()).extracting(Attendee.Snapshot::userId, Attendee.Snapshot::response)
                    .containsExactly(tuple(world.jsmithId, AttendeeResponse.INVITED),
                            tuple(world.organizerId, AttendeeResponse.ACCEPTED));
            assertThat(world.eventPublisher.published()).singleElement()
                    .isInstanceOfSatisfying(ReservationTransferred.class, event -> {
                        assertThat(event.reservationId()).isEqualTo(id.value());
                        assertThat(event.roomId()).isEqualTo(ROOM_ID);
                        assertThat(event.start()).isEqualTo(at(TUESDAY, "09:00"));
                        assertThat(event.end()).isEqualTo(at(TUESDAY, "10:00"));
                        assertThat(event.previousOrganizerId()).isEqualTo(world.organizerId);
                        assertThat(event.newOrganizerId()).isEqualTo(world.akumarId);
                    });
        }

        @Test
        @DisplayName("removing the new organizer from the attendees, the meeting not counting against them")
        void removingTheNewOrganizerFromTheAttendees() {
            var id = world.book("09:00", "10:00", List.of("jsmith", "akumar"));
            world.respond(id, world.jsmithId, AttendeeResponse.ACCEPTED);

            handler.handle(new TransferReservationCommand(id, world.organizerId, "jsmith"));

            var transferred = world.stored(id);
            assertThat(transferred.organizerId()).isEqualTo(world.jsmithId);
            assertThat(transferred.attendees()).extracting(Attendee.Snapshot::userId)
                    .containsExactly(world.akumarId, world.organizerId);
            assertThat(transferred.attendeeCount()).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("fails, checking the rules in order")
    class Fails {

        @Test
        @DisplayName("with RESERVATION_NOT_FOUND for an unknown reservation or a stranger")
        void forAnUnknownReservationOrAStranger() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(ReservationId.generate(), "akumar", "RESERVATION_NOT_FOUND");
            assertFailsWith(id, world.strangerId, "akumar", "RESERVATION_NOT_FOUND");
        }

        @Test
        @DisplayName("1. with RESERVATION_NOT_CONFIRMED, even before checking who asks")
        void rule1WhenNotConfirmed() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));
            new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                    .handle(new CancelReservationCommand(id, world.organizerId, false, null));
            world.eventPublisher.clear();

            assertFailsWith(id, world.jsmithId, "akumar", "RESERVATION_NOT_CONFIRMED");
        }

        @Test
        @DisplayName("2. with NOT_ORGANIZER when an invitee asks")
        void rule2WhenAnInviteeAsks() {
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            assertFailsWith(id, world.jsmithId, "akumar", "NOT_ORGANIZER");
        }

        @Test
        @DisplayName("2. with TRANSFER_TO_SELF when the organizer names themselves")
        void rule2WhenTransferredToSelf() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(id, "organizer", "TRANSFER_TO_SELF");
        }

        @Test
        @DisplayName("3. with USER_NOT_FOUND or USER_INACTIVE when the new organizer cannot organize")
        void rule3WhenTheNewOrganizerCannotOrganize() {
            var id = world.book("09:00", "10:00", List.of());

            assertFailsWith(id, "ghost", "USER_NOT_FOUND");
            assertFailsWith(id, "retired", "USER_INACTIVE");
        }

        @Test
        @DisplayName("4. with NEW_ORGANIZER_BUSY when the new organizer has a meeting at that time")
        void rule4WhenTheNewOrganizerIsBusy() {
            var id = world.book("09:00", "10:00", List.of());
            world.book(world.akumarId, OTHER_ROOM_ID, TUESDAY, "09:30", "10:30", List.of(), 0);

            assertFailsWith(id, "akumar", "NEW_ORGANIZER_BUSY");
        }

        @Test
        @DisplayName("4. with DAILY_QUOTA_EXCEEDED when the new organizer already organizes enough that day")
        void rule4WhenTheNewOrganizerReachedTheQuota() {
            var id = world.book("09:00", "10:00", List.of());
            for (var hour = 13; hour <= 16; hour++) {
                world.book(world.akumarId, OTHER_ROOM_ID, TUESDAY, "%02d:00".formatted(hour),
                        "%02d:30".formatted(hour), List.of(), 0);
            }

            assertFailsWith(id, "akumar", "DAILY_QUOTA_EXCEEDED");
        }

        @Test
        @DisplayName("then with CAPACITY_EXCEEDED when the previous organizer no longer fits as an attendee")
        void thenWhenThePreviousOrganizerNoLongerFits() {
            world.roomCatalog.add(ReservationWorld.room(ROOM_ID, 2, true));
            var id = world.book("09:00", "10:00", List.of("jsmith"));

            assertFailsWith(id, "akumar", "CAPACITY_EXCEEDED");
        }

        @Test
        @DisplayName("reporting an inactive user before checking their agenda")
        void reportingAnInactiveUserBeforeTheirAgenda() {
            var id = world.book("09:00", "10:00", List.of());
            world.book(world.retiredId, OTHER_ROOM_ID, TUESDAY, "09:00", "10:00", List.of(), 0);

            assertFailsWith(id, "retired", "USER_INACTIVE");
        }
    }
}
