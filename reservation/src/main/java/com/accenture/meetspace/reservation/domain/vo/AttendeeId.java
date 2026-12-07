package com.accenture.meetspace.reservation.domain.vo;

import com.accenture.meetspace.bootstrap.domain.Id;

import java.util.UUID;

public final class AttendeeId extends Id {

    private AttendeeId(UUID value) {
        super(value);
    }

    public static AttendeeId generate() {
        return new AttendeeId(randomValue());
    }

    public static AttendeeId of(UUID value) {
        return new AttendeeId(value);
    }
}
