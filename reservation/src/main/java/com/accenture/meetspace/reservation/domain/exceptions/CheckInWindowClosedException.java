package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class CheckInWindowClosedException extends BusinessRuleViolationException {

    public CheckInWindowClosedException(Instant closedAt) {
        super("CHECK_IN_WINDOW_CLOSED", "Check-in closed at " + closedAt);
    }
}
