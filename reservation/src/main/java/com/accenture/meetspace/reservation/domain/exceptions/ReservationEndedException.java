package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.Instant;

public class ReservationEndedException extends BusinessRuleViolationException {

    public ReservationEndedException(Instant end) {
        super("RESERVATION_ENDED", "The reservation ended at " + end);
    }
}
