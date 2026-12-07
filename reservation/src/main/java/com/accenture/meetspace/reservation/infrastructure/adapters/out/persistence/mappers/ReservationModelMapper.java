package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.mappers;

import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.AttendeeId;
import com.accenture.meetspace.reservation.domain.vo.BookedRoom;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.CheckIn;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationAttendeeModel;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationModel;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.RoomOccupancyModel;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ReservationModelMapper {

    private final Clock clock;

    public ReservationModelMapper(Clock clock) {
        this.clock = clock;
    }

    public Reservation toDomain(ReservationModel model) {
        return Reservation.restore(new Reservation.Snapshot(
                ReservationId.of(UUID.fromString(model.getId())),
                UUID.fromString(model.getOrganizerId()),
                new BookedRoom(
                        UUID.fromString(model.getRoomId()),
                        UUID.fromString(model.getSiteId()),
                        model.getBookedRoomCode(),
                        model.getBookedRoomName(),
                        model.getBookedSiteName(),
                        ZoneId.of(model.getBookedSiteTimeZone())),
                model.getTitle(),
                model.getDescription(),
                new TimeSlot(model.getStartAt(), model.getEndAt()),
                model.getExternalGuests(),
                model.getStatus(),
                model.getAttendees().stream()
                        .sorted(Comparator.comparing(ReservationAttendeeModel::getCreatedAt)
                                .thenComparing(ReservationAttendeeModel::getId))
                        .map(ReservationModelMapper::toSnapshot)
                        .toList(),
                model.getCancelledBy() == null ? null
                        : new Cancellation(UUID.fromString(model.getCancelledBy()), model.getCancellationReason()),
                model.getCheckedInBy() == null ? null
                        : new CheckIn(UUID.fromString(model.getCheckedInBy()), model.getCheckedInAt())));
    }

    public ReservationModel toNewModel(Reservation.Snapshot snapshot) {
        var model = new ReservationModel();
        model.setId(snapshot.id().value().toString());
        update(model, snapshot);
        return model;
    }

    public void update(ReservationModel model, Reservation.Snapshot snapshot) {
        var bookedRoom = snapshot.bookedRoom();
        model.setOrganizerId(snapshot.organizerId().toString());
        model.setRoomId(bookedRoom.roomId().toString());
        model.setSiteId(bookedRoom.siteId().toString());
        model.setBookedRoomCode(bookedRoom.roomCode());
        model.setBookedRoomName(bookedRoom.roomName());
        model.setBookedSiteName(bookedRoom.siteName());
        model.setBookedSiteTimeZone(bookedRoom.siteTimeZone().getId());
        model.setTitle(snapshot.title());
        model.setDescription(snapshot.description());
        model.setStartAt(snapshot.slot().start());
        model.setEndAt(snapshot.slot().end());
        model.setExternalGuests(snapshot.externalGuests());
        model.setStatus(snapshot.status());
        model.setCancelledBy(snapshot.cancellation() == null ? null : snapshot.cancellation().cancelledBy().toString());
        model.setCancellationReason(snapshot.cancellation() == null ? null : snapshot.cancellation().reason());
        model.setCheckedInBy(snapshot.checkIn() == null ? null : snapshot.checkIn().checkedInBy().toString());
        model.setCheckedInAt(snapshot.checkIn() == null ? null : snapshot.checkIn().checkedInAt());
        updateAttendees(model, snapshot.attendees());
        updateOccupancy(model, snapshot);
    }

    private void updateAttendees(ReservationModel model, List<Attendee.Snapshot> attendees) {
        Map<String, ReservationAttendeeModel> existing = model.getAttendees().stream()
                .filter(attendee -> attendee.getDeletedAt() == null)
                .collect(Collectors.toMap(ReservationAttendeeModel::getId, Function.identity()));
        var kept = attendees.stream().map(attendee -> attendee.id().value().toString()).collect(Collectors.toSet());
        existing.values().stream()
                .filter(attendee -> !kept.contains(attendee.getId()))
                .forEach(attendee -> attendee.setDeletedAt(clock.instant()));
        attendees.forEach(attendee -> {
            var attendeeModel = existing.get(attendee.id().value().toString());
            if (attendeeModel == null) {
                attendeeModel = new ReservationAttendeeModel();
                attendeeModel.setId(attendee.id().value().toString());
                attendeeModel.setReservation(model);
                model.getAttendees().add(attendeeModel);
            }
            attendeeModel.setUserId(attendee.userId().toString());
            attendeeModel.setResponse(attendee.response());
        });
    }

    private void updateOccupancy(ReservationModel model, Reservation.Snapshot snapshot) {
        var roomId = snapshot.bookedRoom().roomId().toString();
        Set<Instant> occupied = snapshot.status().occupiesRoom()
                ? Set.copyOf(snapshot.slot().quarterHours())
                : Set.of();
        var active = model.getOccupancy().stream().filter(slot -> slot.getDeletedAt() == null).toList();
        active.stream()
                .filter(slot -> !occupied.contains(slot.getSlotStart()) || !slot.getRoomId().equals(roomId))
                .forEach(slot -> slot.setDeletedAt(clock.instant()));
        var stillOccupied = active.stream()
                .filter(slot -> slot.getDeletedAt() == null)
                .map(RoomOccupancyModel::getSlotStart)
                .collect(Collectors.toSet());
        occupied.stream()
                .filter(start -> !stillOccupied.contains(start))
                .sorted()
                .forEach(start -> model.getOccupancy().add(occupy(model, roomId, start)));
    }

    private static RoomOccupancyModel occupy(ReservationModel reservation, String roomId, Instant slotStart) {
        var occupancy = new RoomOccupancyModel();
        occupancy.setId(UUID.randomUUID().toString());
        occupancy.setReservation(reservation);
        occupancy.setRoomId(roomId);
        occupancy.setSlotStart(slotStart);
        return occupancy;
    }

    private static Attendee.Snapshot toSnapshot(ReservationAttendeeModel model) {
        return new Attendee.Snapshot(
                AttendeeId.of(UUID.fromString(model.getId())),
                UUID.fromString(model.getUserId()),
                model.getResponse());
    }
}
