package com.accenture.meetspace.reservation.application.port.out.user;

import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserDirectory {

    Optional<Invitee> findByUsername(String username);

    Map<UUID, String> usernamesOf(Set<UUID> userIds);
}
