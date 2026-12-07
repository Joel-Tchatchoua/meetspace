package com.accenture.meetspace.reservation.domain.entities;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.AttendeeId;

import java.util.UUID;

public final class Attendee {

    public record Snapshot(AttendeeId id, UUID userId, AttendeeResponse response) {
    }

    private final AttendeeId id;
    private final UUID userId;
    private AttendeeResponse response;

    private Attendee(AttendeeId id, UUID userId, AttendeeResponse response) {
        this.id = id;
        this.userId = userId;
        this.response = response;
    }

    static Attendee invite(UUID userId) {
        return new Attendee(AttendeeId.generate(), userId, AttendeeResponse.INVITED);
    }

    static Attendee restore(Snapshot snapshot) {
        return new Attendee(snapshot.id(), snapshot.userId(), snapshot.response());
    }

    Snapshot snapshot() {
        return new Snapshot(id, userId, response);
    }
}
