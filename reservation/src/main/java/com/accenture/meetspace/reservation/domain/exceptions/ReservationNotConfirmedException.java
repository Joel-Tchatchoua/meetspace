package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;

public class ReservationNotConfirmedException extends BusinessRuleViolationException {

    public ReservationNotConfirmedException(ReservationStatus status) {
        super("RESERVATION_NOT_CONFIRMED", "The reservation must be confirmed, it is " + status);
    }
}
