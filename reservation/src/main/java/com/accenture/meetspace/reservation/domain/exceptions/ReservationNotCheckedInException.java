package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;

public class ReservationNotCheckedInException extends BusinessRuleViolationException {

    public ReservationNotCheckedInException(ReservationStatus status) {
        super("RESERVATION_NOT_CHECKED_IN", "The reservation must be checked in, it is " + status);
    }
}
