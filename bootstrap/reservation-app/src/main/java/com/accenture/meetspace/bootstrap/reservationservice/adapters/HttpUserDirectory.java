package com.accenture.meetspace.bootstrap.reservationservice.adapters;

import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteCall;
import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteServiceUnavailableException;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.exceptions.UserServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public class HttpUserDirectory implements UserDirectory {

    private final UserServiceClient client;
    private final RemoteCall remoteCall = new RemoteCall("user-service");

    public HttpUserDirectory(UserServiceClient client) {
        this.client = client;
    }

    @Override
    public Optional<Invitee> findByUsername(String username) {
        return call(() -> client.byUsername(username))
                .map(user -> new Invitee(user.username(), user.id(), user.active()));
    }

    @Override
    public Map<UUID, String> usernamesOf(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return call(() -> client.usernames(userIds)).orElseGet(Map::of);
    }

    private <T> Optional<T> call(Supplier<T> request) {
        try {
            return remoteCall.find(request);
        } catch (RemoteServiceUnavailableException unavailable) {
            var exception = new UserServiceUnavailableException();
            exception.initCause(unavailable);
            throw exception;
        }
    }
}
