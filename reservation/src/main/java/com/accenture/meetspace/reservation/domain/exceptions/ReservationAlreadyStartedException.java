package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class ReservationAlreadyStartedException extends BusinessRuleViolationException {

    public ReservationAlreadyStartedException(Instant start) {
        super("RESERVATION_ALREADY_STARTED", "The reservation started at " + start + " and can no longer be changed");
    }
}
