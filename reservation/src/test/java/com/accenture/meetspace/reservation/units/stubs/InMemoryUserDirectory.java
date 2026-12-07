package com.accenture.meetspace.reservation.units.stubs;

import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class InMemoryUserDirectory implements UserDirectory {

    private final Map<String, Invitee> users = new HashMap<>();

    public UUID add(String username, boolean active) {
        var userId = UUID.randomUUID();
        users.put(username, new Invitee(username, userId, active));
        return userId;
    }

    @Override
    public Optional<Invitee> findByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }
}
