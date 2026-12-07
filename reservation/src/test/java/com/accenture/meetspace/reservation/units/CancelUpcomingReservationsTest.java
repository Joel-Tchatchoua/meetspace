package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsResponse;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommandHandler;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.events.ReservationCancelled;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.reservation.units.ReservationWorld.CHECK_IN_POLICY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Cancel the upcoming reservations of a deactivated organizer")
class CancelUpcomingReservationsTest {

    private final ReservationWorld world = new ReservationWorld();
    private final UUID administratorId = UUID.randomUUID();
    private final CancelUpcomingReservationsCommandHandler handler = new CancelUpcomingReservationsCommandHandler(
            world.reservations, world.eventPublisher, world.clock);

    private CancelUpcomingReservationsResponse cancelUpcomingOf(UUID organizerId) {
        return handler.handle(new CancelUpcomingReservationsCommand(organizerId, administratorId));
    }

    @Test
    @DisplayName("cancels each confirmed reservation that has not started, in the name of the administrator")
    void cancelsEachUpcomingReservation() {
        var morning = world.book("09:00", "10:00", List.of("jsmith"));
        var afternoon = world.book("14:00", "15:00", List.of());

        var response = cancelUpcomingOf(world.organizerId);

        assertThat(response.cancelledReservationIds()).containsExactly(morning.value(), afternoon.value());
        assertThat(List.of(world.stored(morning), world.stored(afternoon))).allSatisfy(reservation -> {
            assertThat(reservation.status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(reservation.cancellation())
                    .isEqualTo(new Cancellation(administratorId, "Organizer deactivated"));
        });
        assertThat(world.eventPublisher.published())
                .hasSize(2)
                .allSatisfy(event -> assertThat(event).isInstanceOfSatisfying(ReservationCancelled.class,
                        cancelled -> assertThat(cancelled.cancelledBy()).isEqualTo(administratorId)));
    }

    @Test
    @DisplayName("leaves the reservations of other organizers untouched")
    void leavesOtherOrganizersUntouched() {
        var theirs = world.book(world.jsmithId, ROOM_ID, TUESDAY, "09:00", "10:00", List.of("organizer"), 0);

        var response = cancelUpcomingOf(world.organizerId);

        assertThat(response.cancelledReservationIds()).isEmpty();
        assertThat(world.stored(theirs).status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Test
    @DisplayName("leaves the meetings already started to the check-in and no-show rules")
    void leavesTheMeetingsAlreadyStarted() {
        var checkedIn = world.book("08:00", "08:45", List.of());
        var notCheckedIn = world.book("09:00", "10:00", List.of());
        world.clock.moveTo(at(TUESDAY, "08:05"));
        new CheckInCommandHandler(world.reservations, CHECK_IN_POLICY, world.clock)
                .handle(new CheckInCommand(checkedIn, world.organizerId));
        world.clock.moveTo(at(TUESDAY, "09:10"));

        var response = cancelUpcomingOf(world.organizerId);

        assertThat(response.cancelledReservationIds()).isEmpty();
        assertThat(world.stored(checkedIn).status()).isEqualTo(ReservationStatus.CHECKED_IN);
        assertThat(world.stored(notCheckedIn).status()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    @DisplayName("keeps the trace of a reservation the organizer already cancelled")
    void keepsTheTraceOfAnAlreadyCancelledReservation() {
        var cancelled = world.book("09:00", "10:00", List.of());
        new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                .handle(new CancelReservationCommand(cancelled, world.organizerId, false, "Plans changed"));
        world.eventPublisher.clear();

        var response = cancelUpcomingOf(world.organizerId);

        assertThat(response.cancelledReservationIds()).isEmpty();
        assertThat(world.stored(cancelled).cancellation())
                .isEqualTo(new Cancellation(world.organizerId, "Plans changed"));
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Test
    @DisplayName("is a no-op when replayed")
    void isANoOpWhenReplayed() {
        world.book("09:00", "10:00", List.of());
        cancelUpcomingOf(world.organizerId);
        world.eventPublisher.clear();

        assertThat(cancelUpcomingOf(world.organizerId).cancelledReservationIds()).isEmpty();
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Test
    @DisplayName("requires the organizer and the administrator")
    void requiresTheOrganizerAndTheAdministrator() {
        assertThatThrownBy(() -> new CancelUpcomingReservationsCommand(null, administratorId))
                .isInstanceOf(InvalidCommandException.class)
                .hasFieldOrPropertyWithValue("field", "organizerId");
        assertThatThrownBy(() -> new CancelUpcomingReservationsCommand(world.organizerId, null))
                .isInstanceOf(InvalidCommandException.class)
                .hasFieldOrPropertyWithValue("field", "administratorId");
    }
}
