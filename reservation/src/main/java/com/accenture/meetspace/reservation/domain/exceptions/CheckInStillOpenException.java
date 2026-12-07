package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class CheckInStillOpenException extends BusinessRuleViolationException {

    public CheckInStillOpenException(Instant closesAt) {
        super("CHECK_IN_STILL_OPEN", "Check-in stays open until " + closesAt);
    }
}
