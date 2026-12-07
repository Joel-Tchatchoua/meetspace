package com.accenture.meetspace.reservation.application.port.out.user;

import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.Optional;

public interface UserDirectory {

    Optional<Invitee> findByUsername(String username);
}
