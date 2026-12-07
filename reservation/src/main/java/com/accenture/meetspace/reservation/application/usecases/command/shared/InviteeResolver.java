package com.accenture.meetspace.reservation.application.usecases.command.shared;

import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.vo.Invitee;

import java.util.List;

public final class InviteeResolver {

    private final UserDirectory userDirectory;

    public InviteeResolver(UserDirectory userDirectory) {
        this.userDirectory = userDirectory;
    }

    public Invitee resolve(String username) {
        return userDirectory.findByUsername(username).orElseGet(() -> Invitee.unknown(username));
    }

    public List<Invitee> resolveAll(List<String> usernames) {
        return usernames.stream().map(this::resolve).toList();
    }
}
