package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.util.UUID;

public class OrganizerBusyException extends BusinessRuleViolationException {

    public OrganizerBusyException(UUID organizerId) {
        super("ORGANIZER_BUSY", "User " + organizerId + " already has a meeting at this time");
    }
}
