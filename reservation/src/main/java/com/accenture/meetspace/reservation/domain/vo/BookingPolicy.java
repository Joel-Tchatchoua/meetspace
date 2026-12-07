package com.accenture.meetspace.reservation.domain.vo;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Set;

public record BookingPolicy(Duration minDuration, Duration maxDuration, Set<DayOfWeek> workingDays,
                            LocalTime opensAt, LocalTime closesAt, int dailyQuota) {

    public BookingPolicy {
        Objects.requireNonNull(minDuration, "minDuration");
        Objects.requireNonNull(maxDuration, "maxDuration");
        Objects.requireNonNull(opensAt, "opensAt");
        Objects.requireNonNull(closesAt, "closesAt");
        if (minDuration.isNegative() || minDuration.isZero() || maxDuration.compareTo(minDuration) < 0) {
            throw new IllegalArgumentException("Invalid durations: min " + minDuration + ", max " + maxDuration);
        }
        if (workingDays == null || workingDays.isEmpty()) {
            throw new IllegalArgumentException("At least one working day is required");
        }
        if (!closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException("Business hours must close after they open");
        }
        if (dailyQuota < 1) {
            throw new IllegalArgumentException("The daily quota must be at least 1, got " + dailyQuota);
        }
        workingDays = Set.copyOf(workingDays);
    }

    public boolean allowsDuration(Duration duration) {
        return duration.compareTo(minDuration) >= 0 && duration.compareTo(maxDuration) <= 0;
    }

    public boolean isWorkingDay(DayOfWeek day) {
        return workingDays.contains(day);
    }

    public boolean isWithinBusinessHours(LocalTime start, LocalTime end) {
        return !start.isBefore(opensAt) && !end.isAfter(closesAt);
    }
}
