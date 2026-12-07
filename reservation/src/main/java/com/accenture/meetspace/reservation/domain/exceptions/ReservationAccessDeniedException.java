package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.DomainException;

public abstract class ReservationAccessDeniedException extends DomainException {

    protected ReservationAccessDeniedException(String code, String message) {
        super(code, message);
    }
}
