package com.accenture.meetspace.reservation.domain.entities;

import com.accenture.meetspace.bootstrap.domain.AggregateRoot;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.events.ReservationCancelled;
import com.accenture.meetspace.reservation.domain.events.ReservationCompleted;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.domain.events.ReservationReleased;
import com.accenture.meetspace.reservation.domain.events.ReservationRescheduled;
import com.accenture.meetspace.reservation.domain.events.ReservationTransferred;
import com.accenture.meetspace.reservation.domain.exceptions.CapacityExceededException;
import com.accenture.meetspace.reservation.domain.exceptions.CheckInNotAllowedException;
import com.accenture.meetspace.reservation.domain.exceptions.CheckInStillOpenException;
import com.accenture.meetspace.reservation.domain.exceptions.CheckInWindowClosedException;
import com.accenture.meetspace.reservation.domain.exceptions.CheckInWindowNotOpenException;
import com.accenture.meetspace.reservation.domain.exceptions.DailyQuotaExceededException;
import com.accenture.meetspace.reservation.domain.exceptions.NewOrganizerBusyException;
import com.accenture.meetspace.reservation.domain.exceptions.NewOrganizerInactiveException;
import com.accenture.meetspace.reservation.domain.exceptions.NewOrganizerNotFoundException;
import com.accenture.meetspace.reservation.domain.exceptions.NotInviteeException;
import com.accenture.meetspace.reservation.domain.exceptions.NotOrganizerException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationAlreadyStartedException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationEndedException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotCheckedInException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotConfirmedException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotEndedException;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.exceptions.TransferToSelfException;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookedRoom;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.CheckIn;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class Reservation extends AggregateRoot {

    private static final int ORGANIZER = 1;

    public record Snapshot(ReservationId id, UUID organizerId, BookedRoom bookedRoom, String title, String description,
                           TimeSlot slot, int externalGuests, ReservationStatus status,
                           List<Attendee.Snapshot> attendees, Cancellation cancellation, CheckIn checkIn) {

        public int attendeeCount() {
            return ORGANIZER + attendees.size() + externalGuests;
        }

        public boolean involves(UUID userId) {
            return organizerId.equals(userId) || attendees.stream()
                    .anyMatch(attendee -> attendee.userId().equals(userId)
                            && attendee.response() == AttendeeResponse.ACCEPTED);
        }
    }

    private final ReservationId id;
    private final BookedRoom bookedRoom;
    private final List<Attendee> attendees;
    private UUID organizerId;
    private String title;
    private String description;
    private TimeSlot slot;
    private int externalGuests;
    private ReservationStatus status;
    private Cancellation cancellation;
    private CheckIn checkIn;

    private Reservation(Snapshot snapshot, List<Attendee> attendees) {
        this.id = snapshot.id();
        this.bookedRoom = snapshot.bookedRoom();
        this.attendees = new ArrayList<>(attendees);
        this.organizerId = snapshot.organizerId();
        this.title = snapshot.title();
        this.description = snapshot.description();
        this.slot = snapshot.slot();
        this.externalGuests = snapshot.externalGuests();
        this.status = snapshot.status();
        this.cancellation = snapshot.cancellation();
        this.checkIn = snapshot.checkIn();
    }

    public static Reservation book(ReservationId id, UUID organizerId, RoomDetails room, MeetingDetails meeting,
                                   List<Invitee> invitees, Availability availability, BookingPolicy policy,
                                   Instant now) {
        var slot = TimeSlot.of(meeting.date(), meeting.startTime(), meeting.endTime(), room.timeZone());
        BookingRules.enforce(slot, meeting, room, organizerId, invitees, availability, policy, now);

        var reservation = new Reservation(new Snapshot(id, organizerId, room.asBooked(), meeting.title(),
                meeting.description(), slot, meeting.externalGuests(), ReservationStatus.CONFIRMED, List.of(), null,
                null), invitees.stream().map(invitee -> Attendee.invite(invitee.userId())).toList());
        reservation.record(new ReservationCreated(UUID.randomUUID(), now, id.value(), organizerId, room.roomId(),
                slot.start(), slot.end()));
        return reservation;
    }

    public static Reservation restore(Snapshot snapshot) {
        return new Reservation(snapshot, snapshot.attendees().stream().map(Attendee::restore).toList());
    }

    public Snapshot snapshot() {
        return new Snapshot(id, organizerId, bookedRoom, title, description, slot, externalGuests, status,
                attendees.stream().map(Attendee::snapshot).toList(), cancellation, checkIn);
    }

    public void ensureCanBeRescheduledBy(UUID userId, Instant now) {
        ensureIsVisibleTo(userId);
        ensureIsOrganizedBy(userId);
        ensureIsConfirmed();
        ensureHasNotStarted(now);
    }

    public void reschedule(UUID userId, RoomDetails room, MeetingDetails meeting, List<Invitee> invitees,
                           Availability availability, BookingPolicy policy, Instant now) {
        ensureCanBeRescheduledBy(userId, now);
        var newSlot = TimeSlot.of(meeting.date(), meeting.startTime(), meeting.endTime(), bookedRoom.siteTimeZone());
        BookingRules.enforce(newSlot, meeting, room, organizerId, invitees, availability, policy, now);

        var slotChanged = !newSlot.equals(slot);
        title = meeting.title();
        description = meeting.description();
        externalGuests = meeting.externalGuests();
        slot = newSlot;
        replaceInvitees(invitees, slotChanged);
        if (slotChanged) {
            record(new ReservationRescheduled(UUID.randomUUID(), now, id.value(), bookedRoom.roomId(), slot.start(),
                    slot.end()));
        }
    }

    public void cancelByOrganizer(UUID userId, String reason, Instant now) {
        ensureIsVisibleTo(userId);
        ensureIsOrganizedBy(userId);
        cancel(userId, reason, now);
    }

    public void cancelByAdministrator(UUID administratorId, String reason, Instant now) {
        cancel(administratorId, reason, now);
    }

    public void ensureCanBeTransferredBy(UUID userId) {
        ensureIsVisibleTo(userId);
        ensureIsConfirmed();
        ensureIsOrganizedBy(userId);
    }

    public void transferTo(UUID userId, Invitee newOrganizer, OrganizerAgenda newOrganizerAgenda, RoomDetails room,
                           BookingPolicy policy, Instant now) {
        ensureCanBeTransferredBy(userId);
        if (newOrganizer.is(userId)) {
            throw new TransferToSelfException();
        }
        if (!newOrganizer.exists()) {
            throw new NewOrganizerNotFoundException(newOrganizer.username());
        }
        if (!newOrganizer.active()) {
            throw new NewOrganizerInactiveException(newOrganizer.username());
        }
        if (!newOrganizerAgenda.isFree(slot)) {
            throw new NewOrganizerBusyException(newOrganizer.username());
        }
        if (!newOrganizerAgenda.canOrganizeAnother(policy.dailyQuota())) {
            throw new DailyQuotaExceededException(policy.dailyQuota());
        }
        var attendeesAfterTransfer = attendeeOf(newOrganizer.userId()).isPresent()
                ? attendeeCount()
                : attendeeCount() + 1;
        if (!room.canHost(attendeesAfterTransfer)) {
            throw new CapacityExceededException(attendeesAfterTransfer, room.capacity());
        }

        var previousOrganizerId = organizerId;
        attendees.removeIf(attendee -> attendee.is(newOrganizer.userId()));
        attendees.add(Attendee.alreadyAccepted(previousOrganizerId));
        organizerId = newOrganizer.userId();
        record(new ReservationTransferred(UUID.randomUUID(), now, id.value(), bookedRoom.roomId(), slot.start(),
                slot.end(), previousOrganizerId, organizerId));
    }

    public void checkIn(UUID userId, CheckInPolicy policy, Instant now) {
        ensureIsVisibleTo(userId);
        if (!organizerId.equals(userId) && attendeeOf(userId).filter(Attendee::hasAccepted).isEmpty()) {
            throw new CheckInNotAllowedException(userId);
        }
        ensureIsConfirmed();
        if (now.isBefore(policy.opensAt(slot))) {
            throw new CheckInWindowNotOpenException(policy.opensAt(slot));
        }
        if (now.isAfter(policy.closesAt(slot))) {
            throw new CheckInWindowClosedException(policy.closesAt(slot));
        }
        status = ReservationStatus.CHECKED_IN;
        checkIn = new CheckIn(userId, now);
    }

    public void respond(UUID userId, AttendeeResponse response, Instant now) {
        ensureIsVisibleTo(userId);
        var attendee = attendeeOf(userId).orElseThrow(() -> new NotInviteeException(userId));
        ensureIsConfirmed();
        if (!now.isBefore(slot.end())) {
            throw new ReservationEndedException(slot.end());
        }
        attendee.respond(response);
    }

    public void releaseAsNoShow(CheckInPolicy policy, Instant now) {
        ensureIsConfirmed();
        if (!now.isAfter(policy.closesAt(slot))) {
            throw new CheckInStillOpenException(policy.closesAt(slot));
        }
        status = ReservationStatus.NO_SHOW;
        record(new ReservationReleased(UUID.randomUUID(), now, id.value(), bookedRoom.roomId(), slot.start(),
                slot.end()));
    }

    public void complete(Instant now) {
        if (status != ReservationStatus.CHECKED_IN) {
            throw new ReservationNotCheckedInException(status);
        }
        if (now.isBefore(slot.end())) {
            throw new ReservationNotEndedException(slot.end());
        }
        status = ReservationStatus.COMPLETED;
        record(new ReservationCompleted(UUID.randomUUID(), now, id.value(), bookedRoom.roomId(), slot.start(),
                slot.end()));
    }

    private void cancel(UUID cancelledBy, String reason, Instant now) {
        ensureIsConfirmed();
        status = ReservationStatus.CANCELLED;
        cancellation = new Cancellation(cancelledBy, reason);
        record(new ReservationCancelled(UUID.randomUUID(), now, id.value(), bookedRoom.roomId(), slot.start(),
                slot.end(), cancelledBy));
    }

    private void replaceInvitees(List<Invitee> invitees, boolean slotChanged) {
        var kept = new ArrayList<Attendee>();
        for (var invitee : invitees) {
            var attendee = attendeeOf(invitee.userId()).orElseGet(() -> Attendee.invite(invitee.userId()));
            if (slotChanged) {
                attendee.inviteAgain();
            }
            kept.add(attendee);
        }
        attendees.clear();
        attendees.addAll(kept);
    }

    private Optional<Attendee> attendeeOf(UUID userId) {
        return attendees.stream().filter(attendee -> attendee.is(userId)).findFirst();
    }

    private int attendeeCount() {
        return ORGANIZER + attendees.size() + externalGuests;
    }

    private void ensureIsVisibleTo(UUID userId) {
        if (!organizerId.equals(userId) && attendeeOf(userId).isEmpty()) {
            throw new ReservationNotFoundException(id);
        }
    }

    private void ensureIsOrganizedBy(UUID userId) {
        if (!organizerId.equals(userId)) {
            throw new NotOrganizerException(userId);
        }
    }

    private void ensureIsConfirmed() {
        if (status != ReservationStatus.CONFIRMED) {
            throw new ReservationNotConfirmedException(status);
        }
    }

    private void ensureHasNotStarted(Instant now) {
        if (!slot.startsAfter(now)) {
            throw new ReservationAlreadyStartedException(slot.start());
        }
    }
}
