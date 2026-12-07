package com.accenture.meetspace.reservation.integration;

import com.accenture.meetspace.bootstrap.test.integration.JpaIntegrationTest;
import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.exceptions.RoomSlotTakenException;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.CheckIn;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.mappers.ReservationModelMapper;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.repositories.JpaReservationRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JpaIntegrationTest
@Import({JpaReservationRepository.class, ReservationModelMapper.class})
@DisplayName("JpaReservationRepository")
class JpaReservationRepositoryTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final TimeSlot WHOLE_TUESDAY = TimeSlot.wholeDay(TUESDAY, MAURITIUS);
    private static final BookingPolicy POLICY = new BookingPolicy(Duration.ofMinutes(15), Duration.ofHours(4),
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(8, 0), LocalTime.of(19, 0), 4);
    private static final UUID ROOM_ID = UUID.randomUUID();
    private static final UUID OTHER_ROOM_ID = UUID.randomUUID();
    private static final UUID ORGANIZER_ID = UUID.randomUUID();
    private static final Invitee JSMITH = new Invitee("jsmith", UUID.randomUUID(), true);

    @Autowired
    JpaReservationRepository repository;

    @Autowired
    EntityManager entityManager;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbc;

    private static RoomDetails room(UUID roomId) {
        return new RoomDetails(roomId, "R101", "Dodo", 8, true, UUID.randomUUID(), "Ebène", MAURITIUS);
    }

    private static Reservation booked(UUID roomId, UUID organizerId, String start, String end,
                                      List<Invitee> invitees) {
        var meeting = new MeetingDetails("Sprint planning", "Sprint 42", TUESDAY, LocalTime.parse(start),
                LocalTime.parse(end), 1);
        var nothingBooked = new Availability(new RoomAgenda(List.of()), new OrganizerAgenda(List.of(), 0));
        return Reservation.book(ReservationId.generate(), organizerId, room(roomId), meeting, invitees,
                nothingBooked, POLICY, MONDAY_10_AM);
    }

    private static Reservation booked(String start, String end) {
        return booked(ROOM_ID, ORGANIZER_ID, start, end, List.of());
    }

    private static Reservation withStatus(Reservation reservation, ReservationStatus status) {
        var snapshot = reservation.snapshot();
        var cancellation = status == ReservationStatus.CANCELLED
                ? new Cancellation(snapshot.organizerId(), "Plans changed")
                : null;
        var checkIn = status == ReservationStatus.CHECKED_IN || status == ReservationStatus.COMPLETED
                ? new CheckIn(snapshot.organizerId(), snapshot.slot().start())
                : null;
        return Reservation.restore(new Reservation.Snapshot(snapshot.id(), snapshot.organizerId(), snapshot.bookedRoom(),
                snapshot.title(), snapshot.description(), snapshot.slot(), snapshot.externalGuests(), status,
                snapshot.attendees(), cancellation, checkIn));
    }

    private static Reservation withAcceptedAttendees(Reservation reservation) {
        var snapshot = reservation.snapshot();
        return Reservation.restore(new Reservation.Snapshot(snapshot.id(), snapshot.organizerId(), snapshot.bookedRoom(),
                snapshot.title(), snapshot.description(), snapshot.slot(), snapshot.externalGuests(),
                snapshot.status(), snapshot.attendees().stream()
                .map(attendee -> new Attendee.Snapshot(attendee.id(), attendee.userId(), AttendeeResponse.ACCEPTED))
                .toList(), snapshot.cancellation(), snapshot.checkIn()));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private int activeSlots(UUID roomId) {
        return jdbc.queryForObject(
                "select count(*) from room_occupancy where room_id = ? and deleted_at is null",
                Integer.class, roomId.toString());
    }

    @Nested
    @DisplayName("save and findById")
    class SaveAndFindById {

        @Test
        @DisplayName("persist a reservation with its booked room and attendees")
        void persistAReservationWithItsBookedRoomAndAttendees() {
            var reservation = booked(ROOM_ID, ORGANIZER_ID, "09:00", "10:00", List.of(JSMITH));
            var expected = reservation.snapshot();

            repository.save(reservation);
            flushAndClear();

            assertThat(repository.findById(expected.id()).orElseThrow().snapshot()).isEqualTo(expected);
        }

        @Test
        @DisplayName("update the status of an existing reservation")
        void updateTheStatusOfAnExistingReservation() {
            var reservation = booked("09:00", "10:00");
            repository.save(reservation);
            flushAndClear();

            repository.save(withStatus(repository.findById(reservation.snapshot().id()).orElseThrow(),
                    ReservationStatus.CANCELLED));
            flushAndClear();

            assertThat(repository.findById(reservation.snapshot().id()).orElseThrow().snapshot().status())
                    .isEqualTo(ReservationStatus.CANCELLED);
        }

        @Test
        @DisplayName("find nothing for an unknown id")
        void findNothingForAnUnknownId() {
            assertThat(repository.findById(ReservationId.generate())).isEmpty();
        }
    }

    @Nested
    @DisplayName("room occupancy")
    class RoomOccupancy {

        @Test
        @DisplayName("are taken for each quarter hour of a confirmed reservation")
        void areTakenForEachQuarterHour() {
            repository.save(booked("09:00", "10:00"));

            flushAndClear();

            assertThat(activeSlots(ROOM_ID)).isEqualTo(4);
        }

        @Test
        @DisplayName("are freed when the reservation no longer occupies the room")
        void areFreedWhenTheReservationNoLongerOccupiesTheRoom() {
            var reservation = booked("09:00", "10:00");
            repository.save(reservation);
            flushAndClear();

            repository.save(withStatus(repository.findById(reservation.snapshot().id()).orElseThrow(),
                    ReservationStatus.CANCELLED));
            flushAndClear();

            assertThat(activeSlots(ROOM_ID)).isZero();
        }

        @Test
        @DisplayName("can be booked again once freed")
        void canBeBookedAgainOnceFreed() {
            var cancelled = booked("09:00", "10:00");
            repository.save(cancelled);
            flushAndClear();
            repository.save(withStatus(repository.findById(cancelled.snapshot().id()).orElseThrow(),
                    ReservationStatus.CANCELLED));
            flushAndClear();

            repository.save(booked("09:00", "10:00"));
            flushAndClear();

            assertThat(activeSlots(ROOM_ID)).isEqualTo(4);
        }

        @Test
        @DisplayName("allow back to back reservations of the same room")
        void allowBackToBackReservations() {
            repository.save(booked("09:00", "10:00"));
            repository.save(booked(ROOM_ID, UUID.randomUUID(), "10:00", "11:00", List.of()));
            flushAndClear();

            assertThat(activeSlots(ROOM_ID)).isEqualTo(8);
        }

        @Test
        @DisplayName("reject an overlapping reservation of the same room with ROOM_SLOT_TAKEN")
        void rejectAnOverlappingReservation() {
            repository.save(booked("09:00", "10:00"));

            var overlapping = booked(ROOM_ID, UUID.randomUUID(), "09:45", "10:30", List.of());

            assertThatThrownBy(() -> repository.save(overlapping))
                    .isInstanceOf(RoomSlotTakenException.class)
                    .hasFieldOrPropertyWithValue("code", "ROOM_SLOT_TAKEN");
        }
    }

    @Nested
    @DisplayName("roomAgenda")
    class RoomAgendaOf {

        @Test
        @DisplayName("lists the slots of the reservations occupying the room in the window")
        void listsTheSlotsOccupyingTheRoom() {
            var confirmed = booked("09:00", "10:00");
            repository.save(confirmed);
            repository.save(withStatus(booked("11:00", "12:00"), ReservationStatus.CHECKED_IN));
            repository.save(withStatus(booked("13:00", "14:00"), ReservationStatus.CANCELLED));
            repository.save(booked(OTHER_ROOM_ID, ORGANIZER_ID, "15:00", "16:00", List.of()));
            flushAndClear();

            var agenda = repository.roomAgenda(ROOM_ID, WHOLE_TUESDAY, Set.of());

            assertThat(agenda.bookings()).containsExactlyInAnyOrder(
                    confirmed.snapshot().slot(),
                    TimeSlot.of(TUESDAY, LocalTime.of(11, 0), LocalTime.of(12, 0), MAURITIUS));
        }

        @Test
        @DisplayName("ignores the reservations outside the window")
        void ignoresTheReservationsOutsideTheWindow() {
            repository.save(booked("09:00", "10:00"));
            flushAndClear();

            var agenda = repository.roomAgenda(ROOM_ID, TimeSlot.wholeDay(TUESDAY.plusDays(1), MAURITIUS), Set.of());

            assertThat(agenda.bookings()).isEmpty();
        }
    }

    @Nested
    @DisplayName("upcomingOrganizedBy")
    class UpcomingOrganizedBy {

        @Test
        @DisplayName("lists the confirmed reservations of the organizer that start after now, earliest first")
        void listsTheUpcomingConfirmedReservations() {
            var afternoon = booked("14:00", "15:00");
            var morning = booked("09:00", "10:00");
            repository.save(afternoon);
            repository.save(morning);
            repository.save(withStatus(booked("11:00", "12:00"), ReservationStatus.CANCELLED));
            repository.save(booked(OTHER_ROOM_ID, UUID.randomUUID(), "09:00", "10:00", List.of()));
            flushAndClear();

            var upcoming = repository.upcomingOrganizedBy(ORGANIZER_ID, MONDAY_10_AM);

            assertThat(upcoming).containsExactly(morning.snapshot().id(), afternoon.snapshot().id());
        }

        @Test
        @DisplayName("leaves out the reservations starting at now or before, whatever their status")
        void leavesOutTheStartedReservations() {
            var started = booked("09:00", "10:00");
            var checkedIn = withStatus(booked("10:00", "11:00"), ReservationStatus.CHECKED_IN);
            var later = booked("12:00", "13:00");
            repository.save(started);
            repository.save(checkedIn);
            repository.save(later);
            flushAndClear();

            var upcoming = repository.upcomingOrganizedBy(ORGANIZER_ID, started.snapshot().slot().start());

            assertThat(upcoming).containsExactly(later.snapshot().id());
        }
    }

    @Nested
    @DisplayName("agendaOf")
    class AgendaOf {

        @Test
        @DisplayName("lists the meetings the user organizes or accepted, occupying a room")
        void listsTheMeetingsTheUserOrganizesOrAccepted() {
            var organized = booked("09:00", "10:00");
            var accepted = withAcceptedAttendees(booked(OTHER_ROOM_ID, UUID.randomUUID(), "11:00", "12:00",
                    List.of(new Invitee("organizer", ORGANIZER_ID, true))));
            var onlyInvited = booked(OTHER_ROOM_ID, UUID.randomUUID(), "13:00", "14:00",
                    List.of(new Invitee("organizer", ORGANIZER_ID, true)));
            repository.save(organized);
            repository.save(accepted);
            repository.save(onlyInvited);
            repository.save(withStatus(booked("15:00", "16:00"), ReservationStatus.CANCELLED));
            flushAndClear();

            var agenda = repository.agendaOf(ORGANIZER_ID, WHOLE_TUESDAY, Set.of());

            assertThat(agenda.meetings())
                    .containsExactlyInAnyOrder(organized.snapshot().slot(), accepted.snapshot().slot());
        }

        @Test
        @DisplayName("counts the reservations organized that day, except the cancelled ones")
        void countsTheReservationsOrganizedThatDay() {
            repository.save(booked("08:00", "09:00"));
            repository.save(withStatus(booked("09:00", "10:00"), ReservationStatus.COMPLETED));
            repository.save(withStatus(booked("10:00", "11:00"), ReservationStatus.NO_SHOW));
            repository.save(withStatus(booked("11:00", "12:00"), ReservationStatus.CANCELLED));
            repository.save(booked(ROOM_ID, UUID.randomUUID(), "13:00", "14:00", List.of()));
            flushAndClear();

            var agenda = repository.agendaOf(ORGANIZER_ID, WHOLE_TUESDAY, Set.of());

            assertThat(agenda.organizedReservations()).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("agendas of an existing reservation")
    class AgendasOfAnExistingReservation {

        @Test
        @DisplayName("leave out the excluded reservation from the room, the meetings and the count")
        void leaveOutTheExcludedReservation() {
            var excluded = booked("09:00", "10:00");
            var kept = booked("11:00", "12:00");
            repository.save(excluded);
            repository.save(kept);
            flushAndClear();
            var ignored = Set.of(excluded.snapshot().id());

            assertThat(repository.roomAgenda(ROOM_ID, WHOLE_TUESDAY, ignored).bookings())
                    .containsExactly(kept.snapshot().slot());
            var agenda = repository.agendaOf(ORGANIZER_ID, WHOLE_TUESDAY, ignored);
            assertThat(agenda.meetings()).containsExactly(kept.snapshot().slot());
            assertThat(agenda.organizedReservations()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("changes of an existing reservation")
    class ChangesOfAnExistingReservation {

        private List<LocalTime> occupiedQuarterHours(UUID roomId) {
            return jdbc.queryForList("select slot_start from room_occupancy where room_id = ? and deleted_at is null"
                            + " order by slot_start", Timestamp.class, roomId.toString()).stream()
                    .map(start -> start.toInstant().atZone(MAURITIUS).toLocalTime())
                    .toList();
        }

        @Test
        @DisplayName("move the room occupancy with a rescheduled slot, even overlapping the former one")
        void moveTheRoomOccupancy() {
            var reservation = booked(ROOM_ID, ORGANIZER_ID, "09:00", "10:00", List.of(JSMITH));
            repository.save(reservation);
            flushAndClear();
            var stored = repository.findById(reservation.snapshot().id()).orElseThrow();

            stored.reschedule(ORGANIZER_ID, room(ROOM_ID), new MeetingDetails("Sprint planning", null, TUESDAY,
                    LocalTime.of(9, 30), LocalTime.of(10, 30), 0), List.of(JSMITH), new Availability(
                    new RoomAgenda(List.of()), new OrganizerAgenda(List.of(), 0)), POLICY, MONDAY_10_AM);
            repository.save(stored);
            flushAndClear();

            assertThat(occupiedQuarterHours(ROOM_ID)).containsExactly(LocalTime.of(9, 30), LocalTime.of(9, 45),
                    LocalTime.of(10, 0), LocalTime.of(10, 15));
            repository.save(booked(ROOM_ID, UUID.randomUUID(), "09:00", "09:30", List.of()));
            flushAndClear();
            assertThat(activeSlots(ROOM_ID)).isEqualTo(6);
        }

        @Test
        @DisplayName("keep who cancelled and why")
        void keepWhoCancelledAndWhy() {
            var reservation = booked("09:00", "10:00");
            repository.save(reservation);
            flushAndClear();
            var stored = repository.findById(reservation.snapshot().id()).orElseThrow();

            stored.cancelByOrganizer(ORGANIZER_ID, "Plans changed", MONDAY_10_AM);
            repository.save(stored);
            flushAndClear();

            var cancelled = repository.findById(reservation.snapshot().id()).orElseThrow().snapshot();
            assertThat(cancelled.status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(cancelled.cancellation()).isEqualTo(new Cancellation(ORGANIZER_ID, "Plans changed"));
            assertThat(activeSlots(ROOM_ID)).isZero();
        }

        @Test
        @DisplayName("keep who checked in and when")
        void keepWhoCheckedInAndWhen() {
            var reservation = booked("09:00", "10:00");
            repository.save(reservation);
            flushAndClear();
            var stored = repository.findById(reservation.snapshot().id()).orElseThrow();
            var nineOClock = TimeSlot.of(TUESDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), MAURITIUS).start();

            stored.checkIn(ORGANIZER_ID, new CheckInPolicy(Duration.ofMinutes(10), Duration.ofMinutes(15)),
                    nineOClock);
            repository.save(stored);
            flushAndClear();

            var checkedIn = repository.findById(reservation.snapshot().id()).orElseThrow().snapshot();
            assertThat(checkedIn.status()).isEqualTo(ReservationStatus.CHECKED_IN);
            assertThat(checkedIn.checkIn()).isEqualTo(new CheckIn(ORGANIZER_ID, nineOClock));
            assertThat(activeSlots(ROOM_ID)).isEqualTo(4);
        }

        @Test
        @DisplayName("are guarded by the database: a cancellation always says who cancelled")
        void areGuardedByTheDatabase() {
            var reservation = booked("09:00", "10:00");
            repository.save(reservation);
            flushAndClear();

            assertThatThrownBy(() -> jdbc.update("update reservations set status = 'CANCELLED' where id = ?",
                    reservation.snapshot().id().value().toString()))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("ck_reservations_cancellation");
        }
    }

    @Nested
    @DisplayName("concurrent bookings")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    class ConcurrentBookings {

        @Test
        @DisplayName("of the same room for overlapping slots let exactly one succeed")
        void letExactlyOneSucceed() throws Exception {
            var contenders = List.of(
                    booked(ROOM_ID, UUID.randomUUID(), "09:00", "10:00", List.of()),
                    booked(ROOM_ID, UUID.randomUUID(), "09:30", "10:30", List.of()));
            var ready = new CountDownLatch(contenders.size());
            var go = new CountDownLatch(1);
            var outcomes = Collections.synchronizedList(new ArrayList<String>());

            try (var executor = Executors.newFixedThreadPool(contenders.size())) {
                var futures = new ArrayList<Future<?>>();
                for (var contender : contenders) {
                    futures.add(executor.submit(() -> {
                        ready.countDown();
                        go.await();
                        try {
                            new TransactionTemplate(transactionManager)
                                    .executeWithoutResult(status -> repository.save(contender));
                            outcomes.add("BOOKED");
                        } catch (RoomSlotTakenException e) {
                            outcomes.add(e.code());
                        }
                        return null;
                    }));
                }
                ready.await();
                go.countDown();
                for (var future : futures) {
                    future.get();
                }
            }

            assertThat(outcomes).containsExactlyInAnyOrder("BOOKED", "ROOM_SLOT_TAKEN");
            assertThat(activeSlots(ROOM_ID)).isEqualTo(4);
        }
    }
}
