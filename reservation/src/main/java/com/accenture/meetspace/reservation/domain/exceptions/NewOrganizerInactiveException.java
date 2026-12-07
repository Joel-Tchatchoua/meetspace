package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class NewOrganizerInactiveException extends BusinessRuleViolationException {

    public NewOrganizerInactiveException(String username) {
        super("USER_INACTIVE", "User " + username + " is inactive");
    }
}
