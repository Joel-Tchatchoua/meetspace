package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class StartInPastException extends BusinessRuleViolationException {

    public StartInPastException(Instant start) {
        super("START_IN_PAST", "The meeting must start in the future, it starts at " + start);
    }
}
