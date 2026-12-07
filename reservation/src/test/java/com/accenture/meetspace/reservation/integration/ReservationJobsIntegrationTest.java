package com.accenture.meetspace.reservation.integration;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommand;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQuery;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.scheduling.ReservationTransitionJob;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@E2ETest
@DisplayName("Reservation jobs, on MySQL")
class ReservationJobsIntegrationTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);

    @TestConfiguration(proxyBeanMethods = false)
    static class ControlledTime {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(MONDAY_10_AM);
        }
    }

    @Autowired
    MutableClock clock;

    @Autowired
    ReservationRepository reservations;

    @Autowired
    QueryBus queryBus;

    @Autowired
    CommandBus commandBus;

    @Autowired
    BookingPolicy bookingPolicy;

    @Autowired
    CheckInPolicy checkInPolicy;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbc;

    private static Instant at(String time) {
        return TUESDAY.atTime(LocalTime.parse(time)).atZone(MAURITIUS).toInstant();
    }

    private ReservationId booked(String start, String end) {
        var room = new RoomDetails(UUID.randomUUID(), "R101", "Dodo", 8, true, UUID.randomUUID(), "Ebène", MAURITIUS);
        var meeting = new MeetingDetails("Sprint planning", null, TUESDAY, LocalTime.parse(start),
                LocalTime.parse(end), 0);
        var reservation = Reservation.book(ReservationId.generate(), UUID.randomUUID(), room, meeting, List.of(),
                new Availability(new RoomAgenda(List.of()), new OrganizerAgenda(List.of(), 0)), bookingPolicy,
                MONDAY_10_AM);
        inTransaction(() -> reservations.save(reservation));
        return reservation.snapshot().id();
    }

    private ReservationId checkedIn(String start, String end) {
        var id = booked(start, end);
        inTransaction(() -> {
            var reservation = reservations.findById(id).orElseThrow();
            reservation.checkIn(reservation.snapshot().organizerId(), checkInPolicy, at(start));
            reservations.save(reservation);
        });
        return id;
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private ReservationStatus statusOf(ReservationId id) {
        return jdbc.queryForObject("select status from reservations where id = ?", ReservationStatus.class,
                id.value().toString());
    }

    private List<String> outboxEventsOf(ReservationId id) {
        return jdbc.queryForList("select event_type from outbox_events where entity_id = ? order by sequence",
                String.class, id.value().toString());
    }

    private int activeOccupancyOf(ReservationId id) {
        return jdbc.queryForObject("select count(*) from room_occupancy where reservation_id = ? and deleted_at is null",
                Integer.class, id.value().toString());
    }

    private ReservationTransitionJob noShowJob() {
        return new ReservationTransitionJob("No-show release", queryBus, commandBus,
                () -> new FindNoShowCandidatesQuery(100), ReleaseNoShowCommand::new);
    }

    private ReservationTransitionJob completionJob() {
        return new ReservationTransitionJob("Completion", queryBus, commandBus,
                () -> new FindCompletionCandidatesQuery(100), CompleteReservationCommand::new);
    }

    @Test
    @DisplayName("the no-show job releases the room and records reservation.released in the outbox")
    void theNoShowJobReleasesTheRoom() {
        var noShow = booked("09:00", "10:00");
        var stillOpen = booked("09:15", "10:00");
        clock.moveTo(at("09:16"));

        assertThat(noShowJob().runOnce()).isEqualTo(1);

        assertThat(statusOf(noShow)).isEqualTo(ReservationStatus.NO_SHOW);
        assertThat(activeOccupancyOf(noShow)).isZero();
        assertThat(outboxEventsOf(noShow)).containsExactly("reservation.released");
        assertThat(statusOf(stillOpen)).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(outboxEventsOf(stillOpen)).isEmpty();
    }

    @Test
    @DisplayName("the completion job completes checked-in meetings that ended and records reservation.completed")
    void theCompletionJobCompletesEndedMeetings() {
        var ended = checkedIn("09:00", "10:00");
        var running = checkedIn("09:30", "10:30");
        clock.moveTo(at("10:00"));

        assertThat(completionJob().runOnce()).isEqualTo(1);

        assertThat(statusOf(ended)).isEqualTo(ReservationStatus.COMPLETED);
        assertThat(outboxEventsOf(ended)).containsExactly("reservation.completed");
        assertThat(statusOf(running)).isEqualTo(ReservationStatus.CHECKED_IN);
    }

    @Test
    @DisplayName("a check-in that commits first wins, the job then skips the reservation")
    void aCheckInThatCommitsFirstWins() {
        var id = booked("09:00", "10:00");
        clock.moveTo(at("09:16"));
        var candidates = queryBus.ask(new FindNoShowCandidatesQuery(100));
        inTransaction(() -> {
            var reservation = reservations.findById(id).orElseThrow();
            reservation.checkIn(reservation.snapshot().organizerId(), checkInPolicy, at("09:15"));
            reservations.save(reservation);
        });

        candidates.forEach(candidate -> assertThatThrownBy(() -> commandBus.dispatch(
                new ReleaseNoShowCommand(candidate))).hasFieldOrPropertyWithValue("code", "RESERVATION_NOT_CONFIRMED"));

        assertThat(statusOf(id)).isEqualTo(ReservationStatus.CHECKED_IN);
        assertThat(outboxEventsOf(id)).isEmpty();
    }

    @Test
    @DisplayName("a check-in loaded before the job commits loses, leaving a single consistent outcome")
    void aCheckInLoadedBeforeTheJobCommitsLoses() throws Exception {
        var id = booked("09:00", "10:00");
        clock.moveTo(at("09:16"));
        var loaded = new CountDownLatch(1);
        var released = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var checkIn = executor.submit(() -> inTransaction(() -> {
                var reservation = reservations.findById(id).orElseThrow();
                loaded.countDown();
                await(released);
                reservation.checkIn(reservation.snapshot().organizerId(), checkInPolicy, at("09:15"));
                reservations.save(reservation);
            }));
            assertThat(loaded.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(noShowJob().runOnce()).isEqualTo(1);
            released.countDown();

            assertThatThrownBy(() -> checkIn.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ObjectOptimisticLockingFailureException.class);
        }

        assertThat(statusOf(id)).isEqualTo(ReservationStatus.NO_SHOW);
        assertThat(outboxEventsOf(id)).containsExactly("reservation.released");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
