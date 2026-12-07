package com.accenture.meetspace.reservation.domain.vo;

import java.util.UUID;

public record Invitee(String username, UUID userId, boolean active) {

    public static Invitee unknown(String username) {
        return new Invitee(username, null, false);
    }

    public boolean exists() {
        return userId != null;
    }

    public boolean is(UUID otherUserId) {
        return exists() && userId.equals(otherUserId);
    }
}
