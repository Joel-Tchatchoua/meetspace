package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.DomainValidationException;

import java.time.Instant;

public class InvalidTimeSlotException extends DomainValidationException {

    public InvalidTimeSlotException(Instant start, Instant end) {
        super("INVALID_TIME_SLOT", "The end " + end + " must be after the start " + start);
    }
}
