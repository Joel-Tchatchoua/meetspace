package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class CheckInWindowNotOpenException extends BusinessRuleViolationException {

    public CheckInWindowNotOpenException(Instant opensAt) {
        super("CHECK_IN_WINDOW_NOT_OPEN", "Check-in opens at " + opensAt);
    }
}
