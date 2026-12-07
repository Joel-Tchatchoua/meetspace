package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.units.stubs.InMemoryDomainEventPublisher;
import com.accenture.meetspace.reservation.units.stubs.InMemoryReservationRepository;
import com.accenture.meetspace.reservation.units.stubs.InMemoryRoomCatalog;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

final class ReservationWorld {

    static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    static final LocalDate WEDNESDAY = LocalDate.of(2026, 11, 4);
    static final UUID ROOM_ID = UUID.randomUUID();
    static final UUID OTHER_ROOM_ID = UUID.randomUUID();
    static final UUID SITE_ID = UUID.randomUUID();
    static final BookingPolicy POLICY = new BookingPolicy(Duration.ofMinutes(15), Duration.ofHours(4),
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(8, 0), LocalTime.of(19, 0), 4);
    static final CheckInPolicy CHECK_IN_POLICY = new CheckInPolicy(Duration.ofMinutes(10), Duration.ofMinutes(15));

    final MutableClock clock = new MutableClock(MONDAY_10_AM);
    final InMemoryRoomCatalog roomCatalog = new InMemoryRoomCatalog();
    final InMemoryUserDirectory userDirectory = new InMemoryUserDirectory();
    final InMemoryReservationRepository reservations = new InMemoryReservationRepository();
    final InMemoryDomainEventPublisher eventPublisher = new InMemoryDomainEventPublisher();
    final InviteeResolver inviteeResolver = new InviteeResolver(userDirectory);
    final AvailabilityLookup availabilityLookup = new AvailabilityLookup(reservations);

    final UUID organizerId = userDirectory.add("organizer", true);
    final UUID jsmithId = userDirectory.add("jsmith", true);
    final UUID akumarId = userDirectory.add("akumar", true);
    final UUID retiredId = userDirectory.add("retired", false);
    final UUID strangerId = userDirectory.add("stranger", true);

    ReservationWorld() {
        roomCatalog.add(room(ROOM_ID, 8, true));
        roomCatalog.add(room(OTHER_ROOM_ID, 8, true));
    }

    static RoomDetails room(UUID roomId, int capacity, boolean active) {
        return new RoomDetails(roomId, "R101", "Dodo", capacity, active, SITE_ID, "Ebène", MAURITIUS);
    }

    static Instant at(LocalDate date, String time) {
        return date.atTime(LocalTime.parse(time)).atZone(MAURITIUS).toInstant();
    }

    ReservationId book(UUID organizer, UUID roomId, LocalDate date, String start, String end, List<String> invitees,
                       int externalGuests) {
        var id = ReservationId.generate();
        new BookReservationCommandHandler(roomCatalog, inviteeResolver, availabilityLookup, reservations,
                eventPublisher, POLICY, clock)
                .handle(new BookReservationCommand(id, organizer, roomId, "Sprint planning", "Sprint 42", date,
                        LocalTime.parse(start), LocalTime.parse(end), invitees, externalGuests));
        eventPublisher.clear();
        return id;
    }

    ReservationId book(String start, String end, List<String> invitees) {
        return book(organizerId, ROOM_ID, TUESDAY, start, end, invitees, 0);
    }

    void respond(ReservationId id, UUID userId, AttendeeResponse response) {
        new RespondToInvitationCommandHandler(reservations, clock)
                .handle(new RespondToInvitationCommand(id, userId, response));
    }

    Reservation.Snapshot stored(ReservationId id) {
        return reservations.stored(id).orElseThrow();
    }
}
