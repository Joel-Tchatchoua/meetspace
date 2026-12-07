package com.accenture.meetspace.reservation.domain.entities;

import com.accenture.meetspace.reservation.domain.exceptions.CapacityExceededException;
import com.accenture.meetspace.reservation.domain.exceptions.DailyQuotaExceededException;
import com.accenture.meetspace.reservation.domain.exceptions.InvalidDurationException;
import com.accenture.meetspace.reservation.domain.exceptions.InviteeInactiveException;
import com.accenture.meetspace.reservation.domain.exceptions.InviteeNotFoundException;
import com.accenture.meetspace.reservation.domain.exceptions.NonWorkingDayException;
import com.accenture.meetspace.reservation.domain.exceptions.OrganizerBusyException;
import com.accenture.meetspace.reservation.domain.exceptions.OrganizerInvitedException;
import com.accenture.meetspace.reservation.domain.exceptions.OutsideBusinessHoursException;
import com.accenture.meetspace.reservation.domain.exceptions.RoomNotActiveException;
import com.accenture.meetspace.reservation.domain.exceptions.RoomSlotTakenException;
import com.accenture.meetspace.reservation.domain.exceptions.StartInPastException;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class BookingRules {

    private static final int ORGANIZER = 1;

    private BookingRules() {
    }

    static void enforce(TimeSlot slot, MeetingDetails meeting, RoomDetails room, UUID organizerId,
                        List<Invitee> invitees, Availability availability, BookingPolicy policy, Instant now) {
        ensureStartsInFuture(slot, now);
        ensureDurationIsAllowed(slot, policy);
        ensureIsOnAWorkingDay(meeting, policy);
        ensureIsWithinBusinessHours(meeting, policy);
        ensureRoomIsActive(room);
        ensureRoomCanHost(room, ORGANIZER + invitees.size() + meeting.externalGuests());
        ensureInviteesAreValid(invitees, organizerId);
        ensureRoomIsFree(room, availability, slot);
        ensureOrganizerIsFree(organizerId, availability, slot);
        ensureOrganizerIsWithinDailyQuota(availability, policy);
    }

    private static void ensureStartsInFuture(TimeSlot slot, Instant now) {
        if (!slot.startsAfter(now)) {
            throw new StartInPastException(slot.start());
        }
    }

    private static void ensureDurationIsAllowed(TimeSlot slot, BookingPolicy policy) {
        if (!policy.allowsDuration(slot.duration())) {
            throw new InvalidDurationException(slot.duration(), policy.minDuration(), policy.maxDuration());
        }
    }

    private static void ensureIsOnAWorkingDay(MeetingDetails meeting, BookingPolicy policy) {
        if (!policy.isWorkingDay(meeting.date().getDayOfWeek())) {
            throw new NonWorkingDayException(meeting.date().getDayOfWeek());
        }
    }

    private static void ensureIsWithinBusinessHours(MeetingDetails meeting, BookingPolicy policy) {
        if (!policy.isWithinBusinessHours(meeting.startTime(), meeting.endTime())) {
            throw new OutsideBusinessHoursException(policy.opensAt(), policy.closesAt());
        }
    }

    private static void ensureRoomIsActive(RoomDetails room) {
        if (!room.active()) {
            throw new RoomNotActiveException(room.roomId());
        }
    }

    private static void ensureRoomCanHost(RoomDetails room, int attendees) {
        if (!room.canHost(attendees)) {
            throw new CapacityExceededException(attendees, room.capacity());
        }
    }

    private static void ensureInviteesAreValid(List<Invitee> invitees, UUID organizerId) {
        invitees.stream().filter(invitee -> !invitee.exists()).findFirst().ifPresent(invitee -> {
            throw new InviteeNotFoundException(invitee.username());
        });
        invitees.stream().filter(invitee -> !invitee.active()).findFirst().ifPresent(invitee -> {
            throw new InviteeInactiveException(invitee.username());
        });
        if (invitees.stream().anyMatch(invitee -> invitee.is(organizerId))) {
            throw new OrganizerInvitedException();
        }
    }

    private static void ensureRoomIsFree(RoomDetails room, Availability availability, TimeSlot slot) {
        if (!availability.room().isFree(slot)) {
            throw new RoomSlotTakenException(room.roomId());
        }
    }

    private static void ensureOrganizerIsFree(UUID organizerId, Availability availability, TimeSlot slot) {
        if (!availability.organizer().isFree(slot)) {
            throw new OrganizerBusyException(organizerId);
        }
    }

    private static void ensureOrganizerIsWithinDailyQuota(Availability availability, BookingPolicy policy) {
        if (!availability.organizer().canOrganizeAnother(policy.dailyQuota())) {
            throw new DailyQuotaExceededException(policy.dailyQuota());
        }
    }
}
