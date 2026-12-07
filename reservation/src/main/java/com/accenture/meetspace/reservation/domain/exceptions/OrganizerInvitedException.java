package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class OrganizerInvitedException extends BusinessRuleViolationException {

    public OrganizerInvitedException() {
        super("ORGANIZER_INVITED", "The organizer cannot invite themselves");
    }
}
