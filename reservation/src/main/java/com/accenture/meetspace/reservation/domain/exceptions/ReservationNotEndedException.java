package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class ReservationNotEndedException extends BusinessRuleViolationException {

    public ReservationNotEndedException(Instant end) {
        super("RESERVATION_NOT_ENDED", "The reservation ends at " + end);
    }
}
