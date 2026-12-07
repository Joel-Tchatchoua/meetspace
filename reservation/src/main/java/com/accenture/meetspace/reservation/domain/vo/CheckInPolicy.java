package com.accenture.meetspace.reservation.domain.vo;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record CheckInPolicy(Duration opensBeforeStart, Duration closesAfterStart) {

    public CheckInPolicy {
        Objects.requireNonNull(opensBeforeStart, "opensBeforeStart");
        Objects.requireNonNull(closesAfterStart, "closesAfterStart");
        if (opensBeforeStart.isNegative() || closesAfterStart.isNegative()) {
            throw new IllegalArgumentException("The check-in window cannot have negative bounds");
        }
    }

    public Instant opensAt(TimeSlot slot) {
        return slot.start().minus(opensBeforeStart);
    }

    public Instant closesAt(TimeSlot slot) {
        return slot.start().plus(closesAfterStart);
    }

    public Instant closedForMeetingsStartedBefore(Instant now) {
        return now.minus(closesAfterStart);
    }
}
