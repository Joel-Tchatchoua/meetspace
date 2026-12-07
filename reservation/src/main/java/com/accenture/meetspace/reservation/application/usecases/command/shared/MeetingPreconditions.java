package com.accenture.meetspace.reservation.application.usecases.command.shared;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;
import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNotBlank;

public final class MeetingPreconditions {

    private MeetingPreconditions() {
    }

    public static void requireValidSchedule(String title, LocalDate date, LocalTime startTime, LocalTime endTime) {
        requireNotBlank(title, "title");
        requireNonNull(date, "date");
        requireNonNull(startTime, "startTime");
        requireNonNull(endTime, "endTime");
        if (!endTime.isAfter(startTime)) {
            throw new InvalidCommandException("endTime", "must be after startTime");
        }
        requireAlignedOnSlots(startTime, "startTime");
        requireAlignedOnSlots(endTime, "endTime");
    }

    public static List<String> distinctUsernames(List<String> usernames) {
        if (usernames == null) {
            return List.of();
        }
        if (usernames.stream().anyMatch(username -> username == null || username.isBlank())) {
            throw new InvalidCommandException("inviteeUsernames", "must not contain a blank username");
        }
        return usernames.stream().distinct().toList();
    }

    public static int requirePositiveOrZero(Integer externalGuests) {
        if (externalGuests == null) {
            return 0;
        }
        if (externalGuests < 0) {
            throw new InvalidCommandException("externalGuests", "must be 0 or greater");
        }
        return externalGuests;
    }

    private static void requireAlignedOnSlots(LocalTime time, String field) {
        if (time.getMinute() % TimeSlot.GRANULARITY_IN_MINUTES != 0 || time.getSecond() != 0 || time.getNano() != 0) {
            throw new InvalidCommandException(field,
                    "must be aligned on " + TimeSlot.GRANULARITY_IN_MINUTES + " minute slots");
        }
    }
}
