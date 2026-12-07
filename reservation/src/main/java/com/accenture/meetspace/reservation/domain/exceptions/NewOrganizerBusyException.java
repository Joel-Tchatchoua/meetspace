package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class NewOrganizerBusyException extends BusinessRuleViolationException {

    public NewOrganizerBusyException(String username) {
        super("NEW_ORGANIZER_BUSY", "User " + username + " already has a meeting at this time");
    }
}
