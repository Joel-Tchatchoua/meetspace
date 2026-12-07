package com.accenture.meetspace.reservation.domain.entities;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.AttendeeId;

import java.util.UUID;

public final class Attendee {

    public record Snapshot(AttendeeId id, UUID userId, String username, AttendeeResponse response) {
    }

    private final AttendeeId id;
    private final UUID userId;
    private final String username;
    private AttendeeResponse response;

    private Attendee(AttendeeId id, UUID userId, String username, AttendeeResponse response) {
        this.id = id;
        this.userId = userId;
        this.username = username;
        this.response = response;
    }

    static Attendee invite(UUID userId, String username) {
        return new Attendee(AttendeeId.generate(), userId, username, AttendeeResponse.INVITED);
    }

    static Attendee restore(Snapshot snapshot) {
        return new Attendee(snapshot.id(), snapshot.userId(), snapshot.username(), snapshot.response());
    }

    Snapshot snapshot() {
        return new Snapshot(id, userId, username, response);
    }
}
