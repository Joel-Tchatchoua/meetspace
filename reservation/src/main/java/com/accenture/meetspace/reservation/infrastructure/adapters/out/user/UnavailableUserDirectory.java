package com.accenture.meetspace.reservation.infrastructure.adapters.out.user;

import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.exceptions.UserServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class UnavailableUserDirectory implements UserDirectory {

    @Override
    public Optional<Invitee> findByUsername(String username) {
        throw new UserServiceUnavailableException();
    }

    @Override
    public Map<UUID, String> usernamesOf(Set<UUID> userIds) {
        throw new UserServiceUnavailableException();
    }
}
