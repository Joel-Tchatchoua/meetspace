package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class InviteeInactiveException extends BusinessRuleViolationException {

    public InviteeInactiveException(String username) {
        super("INVITEE_INACTIVE", "Invitee " + username + " is not active");
    }
}
