package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.NotFoundException;

public class InviteeNotFoundException extends NotFoundException {

    public InviteeNotFoundException(String username) {
        super("INVITEE_NOT_FOUND", "Invitee " + username + " not found");
    }
}
