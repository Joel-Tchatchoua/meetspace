package com.accenture.meetspace.room.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.room.application.usecases.command.schedule.ApplyReservationChangeCommand;
import com.accenture.meetspace.room.application.usecases.command.schedule.ApplyReservationChangeCommandHandler;
import com.accenture.meetspace.room.application.usecases.command.schedule.ApplyReservationChangeResponse;
import com.accenture.meetspace.room.domain.entities.RoomBooking;
import com.accenture.meetspace.room.domain.enums.ReservationChangeKind;
import com.accenture.meetspace.room.domain.vo.ReservationChange;
import com.accenture.meetspace.room.units.stubs.InMemoryRoomBookingRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static com.accenture.meetspace.room.domain.enums.ReservationChangeKind.BOOKED;
import static com.accenture.meetspace.room.domain.enums.ReservationChangeKind.RELEASED;
import static com.accenture.meetspace.room.domain.enums.ReservationChangeKind.RESCHEDULED;
import static com.accenture.meetspace.room.domain.enums.ReservationChangeKind.TRANSFERRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Apply a reservation change to the room schedule")
class ApplyReservationChangeTest {

    private static final Instant NINE = Instant.parse("2026-11-03T05:00:00Z");
    private static final Instant TEN = NINE.plus(Duration.ofHours(1));
    private static final Instant ELEVEN = TEN.plus(Duration.ofHours(1));

    private final InMemoryRoomBookingRepository bookings = new InMemoryRoomBookingRepository();
    private final ApplyReservationChangeCommandHandler handler = new ApplyReservationChangeCommandHandler(bookings);
    private final UUID reservationId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();

    private ApplyReservationChangeResponse apply(ReservationChangeKind kind, Instant start, Instant end,
                                                 long sequence) {
        return handler.handle(new ApplyReservationChangeCommand(
                new ReservationChange(reservationId, roomId, start, end, kind, sequence)));
    }

    private RoomBooking.Snapshot booking() {
        return bookings.stored(reservationId).orElseThrow();
    }

    @Nested
    @DisplayName("a booking")
    class ABooking {

        @Test
        @DisplayName("makes the room busy on the slot")
        void makesTheRoomBusy() {
            var response = apply(BOOKED, NINE, TEN, 1);

            assertThat(response.applied()).isTrue();
            assertThat(booking()).isEqualTo(new RoomBooking.Snapshot(reservationId, roomId, NINE, TEN, true, 1));
        }
    }

    @Nested
    @DisplayName("after a booking")
    class AfterABooking {

        @Test
        @DisplayName("a rescheduling moves the slot and keeps the room busy")
        void aReschedulingMovesTheSlot() {
            apply(BOOKED, NINE, TEN, 1);

            apply(RESCHEDULED, TEN, ELEVEN, 2);

            assertThat(booking()).isEqualTo(new RoomBooking.Snapshot(reservationId, roomId, TEN, ELEVEN, true, 2));
        }

        @Test
        @DisplayName("a transfer changes nothing but the last sequence")
        void aTransferChangesNothing() {
            apply(BOOKED, NINE, TEN, 1);

            apply(TRANSFERRED, NINE, TEN, 2);

            assertThat(booking()).isEqualTo(new RoomBooking.Snapshot(reservationId, roomId, NINE, TEN, true, 2));
        }

        @Test
        @DisplayName("a release (cancellation, no-show or completion) frees the room")
        void aReleaseFreesTheRoom() {
            apply(BOOKED, NINE, TEN, 1);

            apply(RELEASED, NINE, TEN, 2);

            assertThat(booking().active()).isFalse();
        }
    }

    @Nested
    @DisplayName("ignores, without saving,")
    class Ignores {

        @Test
        @DisplayName("an event older than the last one applied")
        void anOlderEvent() {
            apply(BOOKED, NINE, TEN, 1);
            apply(RELEASED, NINE, TEN, 3);

            var response = apply(RESCHEDULED, TEN, ELEVEN, 2);

            assertThat(response.applied()).isFalse();
            assertThat(booking()).isEqualTo(new RoomBooking.Snapshot(reservationId, roomId, NINE, TEN, false, 3));
            assertThat(bookings.saves()).isEqualTo(2);
        }

        @Test
        @DisplayName("the same event applied again")
        void theSameEventAgain() {
            apply(BOOKED, NINE, TEN, 1);

            assertThat(apply(BOOKED, NINE, TEN, 1).applied()).isFalse();
            assertThat(bookings.saves()).isOne();
        }
    }

    @Nested
    @DisplayName("without any earlier event, for example after a replay from the dead-letter queue,")
    class WithoutEarlierEvent {

        @Test
        @DisplayName("tracks a rescheduled reservation as busy on its new slot")
        void tracksARescheduledReservationAsBusy() {
            apply(RESCHEDULED, TEN, ELEVEN, 5);

            assertThat(booking()).isEqualTo(new RoomBooking.Snapshot(reservationId, roomId, TEN, ELEVEN, true, 5));
        }

        @Test
        @DisplayName("tracks a released reservation as free, so that a late booking event cannot occupy the room")
        void tracksAReleasedReservationAsFree() {
            apply(RELEASED, NINE, TEN, 5);

            apply(BOOKED, NINE, TEN, 4);

            assertThat(booking().active()).isFalse();
        }
    }

    @Test
    @DisplayName("requires a change")
    void requiresAChange() {
        assertThatThrownBy(() -> new ApplyReservationChangeCommand(null))
                .isInstanceOf(InvalidCommandException.class)
                .hasFieldOrPropertyWithValue("field", "change");
    }

    @Test
    @DisplayName("refuses a slot that ends before it starts")
    void refusesAnInvertedSlot() {
        assertThatThrownBy(() -> new ReservationChange(reservationId, roomId, TEN, NINE, BOOKED, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
