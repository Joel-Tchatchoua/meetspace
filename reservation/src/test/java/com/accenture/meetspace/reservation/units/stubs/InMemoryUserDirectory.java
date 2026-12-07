package com.accenture.meetspace.reservation.units.stubs;

import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class InMemoryUserDirectory implements UserDirectory {

    private final Map<String, Invitee> users = new ConcurrentHashMap<>();

    public UUID add(String username, boolean active) {
        var userId = UUID.randomUUID();
        users.put(username, new Invitee(username, userId, active));
        return userId;
    }

    public Optional<UUID> idOf(String username) {
        return Optional.ofNullable(users.get(username)).map(Invitee::userId);
    }

    @Override
    public Optional<Invitee> findByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }

    @Override
    public Map<UUID, String> usernamesOf(Set<UUID> userIds) {
        return users.values().stream()
                .filter(user -> userIds.contains(user.userId()))
                .collect(Collectors.toMap(Invitee::userId, Invitee::username));
    }
}
