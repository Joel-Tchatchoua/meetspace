package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.application.query.Query;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommand;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowResponse;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQueryHandler;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.events.ReservationCompleted;
import com.accenture.meetspace.reservation.domain.events.ReservationReleased;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.scheduling.ReservationTransitionJob;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.accenture.meetspace.reservation.units.ReservationWorld.CHECK_IN_POLICY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.ROOM_ID;
import static com.accenture.meetspace.reservation.units.ReservationWorld.TUESDAY;
import static com.accenture.meetspace.reservation.units.ReservationWorld.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("No-show release and completion")
class NoShowAndCompletionTest {

    private final ReservationWorld world = new ReservationWorld();
    private final ReleaseNoShowCommandHandler release = new ReleaseNoShowCommandHandler(world.reservations,
            world.eventPublisher, CHECK_IN_POLICY, world.clock);
    private final CompleteReservationCommandHandler complete = new CompleteReservationCommandHandler(
            world.reservations, world.eventPublisher, world.clock);
    private final FindNoShowCandidatesQueryHandler noShowCandidates = new FindNoShowCandidatesQueryHandler(
            world.reservations, CHECK_IN_POLICY, world.clock);
    private final FindCompletionCandidatesQueryHandler completionCandidates =
            new FindCompletionCandidatesQueryHandler(world.reservations, world.clock);

    private ReservationId checkedIn(String start, String end) {
        var id = world.book(start, end, List.of());
        var previous = world.clock.instant();
        world.clock.moveTo(at(TUESDAY, start));
        new CheckInCommandHandler(world.reservations, CHECK_IN_POLICY, world.clock)
                .handle(new CheckInCommand(id, world.organizerId));
        world.clock.moveTo(previous);
        return id;
    }

    private void assertFailsWith(Runnable action, ReservationId id, String code) {
        var before = world.stored(id);
        assertThatThrownBy(action::run).hasFieldOrPropertyWithValue("code", code);
        assertThat(world.stored(id)).isEqualTo(before);
        assertThat(world.eventPublisher.published()).isEmpty();
    }

    @Nested
    @DisplayName("releasing a no-show")
    class ReleasingANoShow {

        @Test
        @DisplayName("marks NO_SHOW once the check-in window has closed, frees the room and announces it")
        void marksNoShowOnceTheWindowHasClosed() {
            var id = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "09:16"));

            var response = release.handle(new ReleaseNoShowCommand(id));

            assertThat(response).isEqualTo(new ReleaseNoShowResponse(id.value(), true));
            assertThat(world.stored(id).status()).isEqualTo(ReservationStatus.NO_SHOW);
            assertThat(world.reservations.roomAgenda(ROOM_ID, world.stored(id).slot(), Set.of()).bookings())
                    .isEmpty();
            assertThat(world.eventPublisher.published()).singleElement()
                    .isInstanceOfSatisfying(ReservationReleased.class, event -> {
                        assertThat(event.reservationId()).isEqualTo(id.value());
                        assertThat(event.roomId()).isEqualTo(ROOM_ID);
                        assertThat(event.start()).isEqualTo(at(TUESDAY, "09:00"));
                        assertThat(event.end()).isEqualTo(at(TUESDAY, "10:00"));
                        assertThat(event.occurredOn()).isEqualTo(at(TUESDAY, "09:16"));
                    });
        }

        @Test
        @DisplayName("refuses with CHECK_IN_STILL_OPEN up to 15 minutes after the start")
        void refusesWhileTheWindowIsOpen() {
            var id = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "09:15"));

            assertFailsWith(() -> release.handle(new ReleaseNoShowCommand(id)), id, "CHECK_IN_STILL_OPEN");
        }

        @Test
        @DisplayName("refuses with RESERVATION_NOT_CONFIRMED a reservation checked in or cancelled meanwhile")
        void refusesAReservationThatChangedMeanwhile() {
            var checkedIn = checkedIn("09:00", "10:00");
            var cancelled = world.book("11:00", "12:00", List.of());
            new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                    .handle(new CancelReservationCommand(cancelled, world.organizerId, false, null));
            world.eventPublisher.clear();
            world.clock.moveTo(at(TUESDAY, "13:00"));

            assertFailsWith(() -> release.handle(new ReleaseNoShowCommand(checkedIn)), checkedIn,
                    "RESERVATION_NOT_CONFIRMED");
            assertFailsWith(() -> release.handle(new ReleaseNoShowCommand(cancelled)), cancelled,
                    "RESERVATION_NOT_CONFIRMED");
        }
    }

    @Nested
    @DisplayName("completing a meeting")
    class CompletingAMeeting {

        @Test
        @DisplayName("marks COMPLETED once a checked-in meeting has ended, and announces it")
        void marksCompletedOnceEnded() {
            var id = checkedIn("09:00", "10:00");
            world.clock.moveTo(at(TUESDAY, "10:00"));

            var response = complete.handle(new CompleteReservationCommand(id));

            assertThat(response).isEqualTo(new CompleteReservationResponse(id.value(), true));
            assertThat(world.stored(id).status()).isEqualTo(ReservationStatus.COMPLETED);
            assertThat(world.eventPublisher.published()).singleElement()
                    .isInstanceOfSatisfying(ReservationCompleted.class, event -> {
                        assertThat(event.reservationId()).isEqualTo(id.value());
                        assertThat(event.end()).isEqualTo(at(TUESDAY, "10:00"));
                    });
        }

        @Test
        @DisplayName("refuses with RESERVATION_NOT_ENDED before the end")
        void refusesBeforeTheEnd() {
            var id = checkedIn("09:00", "10:00");
            world.clock.moveTo(at(TUESDAY, "09:59"));

            assertFailsWith(() -> complete.handle(new CompleteReservationCommand(id)), id, "RESERVATION_NOT_ENDED");
        }

        @Test
        @DisplayName("refuses with RESERVATION_NOT_CHECKED_IN a meeting nobody checked into")
        void refusesAMeetingNobodyCheckedInto() {
            var id = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "10:00"));

            assertFailsWith(() -> complete.handle(new CompleteReservationCommand(id)), id,
                    "RESERVATION_NOT_CHECKED_IN");
        }
    }

    @Nested
    @DisplayName("candidates")
    class Candidates {

        @Test
        @DisplayName("for no-show are the confirmed reservations whose check-in closed, oldest first, within the limit")
        void forNoShow() {
            var nine = world.book("09:00", "10:00", List.of());
            var eight = world.book("08:00", "08:30", List.of());
            world.book(world.jsmithId, ReservationWorld.OTHER_ROOM_ID, TUESDAY, "09:15", "10:00", List.of(), 0);
            checkedIn("08:30", "08:45");
            world.clock.moveTo(at(TUESDAY, "09:16"));

            assertThat(noShowCandidates.handle(new FindNoShowCandidatesQuery(10))).containsExactly(eight, nine);
            assertThat(noShowCandidates.handle(new FindNoShowCandidatesQuery(1))).containsExactly(eight);
        }

        @Test
        @DisplayName("for completion are the checked-in reservations that have ended")
        void forCompletion() {
            var ended = checkedIn("09:00", "10:00");
            checkedIn("10:00", "11:00");
            world.clock.moveTo(at(TUESDAY, "10:00"));

            assertThat(completionCandidates.handle(new FindCompletionCandidatesQuery(10))).containsExactly(ended);
        }
    }

    @Nested
    @DisplayName("a transition job")
    class ATransitionJob {

        private final QueryBus queryBus = new QueryBus() {
            @Override
            @SuppressWarnings("unchecked")
            public <R> R ask(Query<R> query) {
                return (R) noShowCandidates.handle((FindNoShowCandidatesQuery) query);
            }
        };

        private final CommandBus commandBus = new CommandBus() {
            @Override
            @SuppressWarnings("unchecked")
            public <R> R dispatch(Command<R> command) {
                return (R) release.handle((ReleaseNoShowCommand) command);
            }
        };

        @Test
        @DisplayName("releases every candidate, skipping one that changed meanwhile without stopping")
        void releasesEveryCandidateAndSkipsTheOnesThatChanged() {
            var first = world.book("08:00", "08:30", List.of());
            var changedMeanwhile = world.book("09:00", "10:00", List.of());
            var last = world.book(world.jsmithId, ReservationWorld.OTHER_ROOM_ID, TUESDAY, "09:00", "10:00",
                    List.of(), 0);
            world.clock.moveTo(at(TUESDAY, "09:16"));
            var cancelBeforeRelease = new CommandBus() {
                @Override
                public <R> R dispatch(Command<R> command) {
                    if (((ReleaseNoShowCommand) command).reservationId().equals(changedMeanwhile)) {
                        new CancelReservationCommandHandler(world.reservations, world.eventPublisher, world.clock)
                                .handle(new CancelReservationCommand(changedMeanwhile, world.organizerId, false,
                                        null));
                    }
                    return commandBus.dispatch(command);
                }
            };
            var job = new ReservationTransitionJob("No-show release", queryBus, cancelBeforeRelease,
                    () -> new FindNoShowCandidatesQuery(10), ReleaseNoShowCommand::new);

            assertThat(job.runOnce()).isEqualTo(2);

            assertThat(world.stored(first).status()).isEqualTo(ReservationStatus.NO_SHOW);
            assertThat(world.stored(changedMeanwhile).status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(world.stored(last).status()).isEqualTo(ReservationStatus.NO_SHOW);
        }

        @Test
        @DisplayName("goes on after an unexpected failure, which the next run retries")
        void goesOnAfterAnUnexpectedFailure() {
            var failing = world.book("08:00", "08:30", List.of());
            var healthy = world.book("09:00", "10:00", List.of());
            world.clock.moveTo(at(TUESDAY, "09:16"));
            var job = new ReservationTransitionJob("No-show release", queryBus, new CommandBus() {
                @Override
                public <R> R dispatch(Command<R> command) {
                    if (((ReleaseNoShowCommand) command).reservationId().equals(failing)) {
                        throw new IllegalStateException("database hiccup");
                    }
                    return commandBus.dispatch(command);
                }
            }, () -> new FindNoShowCandidatesQuery(10), ReleaseNoShowCommand::new);

            assertThat(job.runOnce()).isEqualTo(1);

            assertThat(world.stored(failing).status()).isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(world.stored(healthy).status()).isEqualTo(ReservationStatus.NO_SHOW);
        }
    }
}
