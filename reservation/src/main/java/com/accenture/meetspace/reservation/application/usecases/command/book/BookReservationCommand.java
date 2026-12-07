package com.accenture.meetspace.reservation.application.usecases.command.book;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;
import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNotBlank;

public record BookReservationCommand(ReservationId reservationId, UUID organizerId, UUID roomId, String title,
                                     String description, LocalDate date, LocalTime startTime, LocalTime endTime,
                                     List<String> inviteeUsernames, Integer externalGuests)
        implements Command<BookReservationResponse> {

    public BookReservationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(organizerId, "organizerId");
        requireNonNull(roomId, "roomId");
        requireNotBlank(title, "title");
        requireNonNull(date, "date");
        requireNonNull(startTime, "startTime");
        requireNonNull(endTime, "endTime");
        requireEndAfterStart(startTime, endTime);
        requireAlignedOnSlots(startTime, "startTime");
        requireAlignedOnSlots(endTime, "endTime");
        inviteeUsernames = distinctUsernames(inviteeUsernames);
        externalGuests = requirePositiveOrZero(externalGuests);
    }

    public MeetingDetails meeting() {
        return new MeetingDetails(title, description, date, startTime, endTime, externalGuests);
    }

    private static void requireEndAfterStart(LocalTime startTime, LocalTime endTime) {
        if (!endTime.isAfter(startTime)) {
            throw new InvalidCommandException("endTime", "must be after startTime");
        }
    }

    private static void requireAlignedOnSlots(LocalTime time, String field) {
        if (time.getMinute() % TimeSlot.GRANULARITY_IN_MINUTES != 0 || time.getSecond() != 0 || time.getNano() != 0) {
            throw new InvalidCommandException(field,
                    "must be aligned on " + TimeSlot.GRANULARITY_IN_MINUTES + " minute slots");
        }
    }

    private static List<String> distinctUsernames(List<String> usernames) {
        if (usernames == null) {
            return List.of();
        }
        if (usernames.stream().anyMatch(username -> username == null || username.isBlank())) {
            throw new InvalidCommandException("inviteeUsernames", "must not contain a blank username");
        }
        return usernames.stream().distinct().toList();
    }

    private static int requirePositiveOrZero(Integer externalGuests) {
        if (externalGuests == null) {
            return 0;
        }
        if (externalGuests < 0) {
            throw new InvalidCommandException("externalGuests", "must be 0 or greater");
        }
        return externalGuests;
    }
}
