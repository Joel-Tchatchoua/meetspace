package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Duration;

public class InvalidDurationException extends BusinessRuleViolationException {

    public InvalidDurationException(Duration duration, Duration min, Duration max) {
        super("INVALID_DURATION", "The duration must be between " + min + " and " + max + ", got " + duration);
    }
}
