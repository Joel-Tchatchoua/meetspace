package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.mappers;

import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.AttendeeId;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomCopy;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationAttendeeModel;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationModel;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationSlotModel;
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
                new RoomCopy(
                        UUID.fromString(model.getRoomId()),
                        model.getRoomCode(),
                        model.getRoomName(),
                        UUID.fromString(model.getSiteId()),
                        model.getSiteName(),
                        ZoneId.of(model.getSiteTimeZone())),
                model.getTitle(),
                model.getDescription(),
                new TimeSlot(model.getStartAt(), model.getEndAt()),
                model.getExternalGuests(),
                model.getStatus(),
                model.getAttendees().stream()
                        .sorted(Comparator.comparing(ReservationAttendeeModel::getCreatedAt)
                                .thenComparing(ReservationAttendeeModel::getUsername))
                        .map(ReservationModelMapper::toSnapshot)
                        .toList()));
    }

    public ReservationModel toNewModel(Reservation.Snapshot snapshot) {
        var model = new ReservationModel();
        model.setId(snapshot.id().value().toString());
        update(model, snapshot);
        return model;
    }

    public void update(ReservationModel model, Reservation.Snapshot snapshot) {
        model.setOrganizerId(snapshot.organizerId().toString());
        model.setRoomId(snapshot.room().roomId().toString());
        model.setRoomCode(snapshot.room().roomCode());
        model.setRoomName(snapshot.room().roomName());
        model.setSiteId(snapshot.room().siteId().toString());
        model.setSiteName(snapshot.room().siteName());
        model.setSiteTimeZone(snapshot.room().timeZone().getId());
        model.setTitle(snapshot.title());
        model.setDescription(snapshot.description());
        model.setStartAt(snapshot.slot().start());
        model.setEndAt(snapshot.slot().end());
        model.setExternalGuests(snapshot.externalGuests());
        model.setStatus(snapshot.status());
        updateAttendees(model, snapshot.attendees());
        updateSlots(model, snapshot);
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
            attendeeModel.setUsername(attendee.username());
            attendeeModel.setResponse(attendee.response());
        });
    }

    private void updateSlots(ReservationModel model, Reservation.Snapshot snapshot) {
        Set<Instant> occupied = snapshot.status().occupiesRoom()
                ? Set.copyOf(snapshot.slot().quarterHours())
                : Set.of();
        var active = model.getSlots().stream().filter(slot -> slot.getDeletedAt() == null).toList();
        active.stream()
                .filter(slot -> !occupied.contains(slot.getSlotStart())
                        || !slot.getRoomId().equals(snapshot.room().roomId().toString()))
                .forEach(slot -> slot.setDeletedAt(clock.instant()));
        var alreadyTaken = active.stream()
                .filter(slot -> slot.getDeletedAt() == null)
                .map(ReservationSlotModel::getSlotStart)
                .collect(Collectors.toSet());
        occupied.stream()
                .filter(start -> !alreadyTaken.contains(start))
                .sorted()
                .forEach(start -> model.getSlots().add(newSlot(model, snapshot.room().roomId(), start)));
    }

    private static ReservationSlotModel newSlot(ReservationModel reservation, UUID roomId, Instant start) {
        var slot = new ReservationSlotModel();
        slot.setId(UUID.randomUUID().toString());
        slot.setReservation(reservation);
        slot.setRoomId(roomId.toString());
        slot.setSlotStart(start);
        return slot;
    }

    private static Attendee.Snapshot toSnapshot(ReservationAttendeeModel model) {
        return new Attendee.Snapshot(
                AttendeeId.of(UUID.fromString(model.getId())),
                UUID.fromString(model.getUserId()),
                model.getUsername(),
                model.getResponse());
    }
}
