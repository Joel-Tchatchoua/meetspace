package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.DomainException;

public abstract class ServiceUnavailableException extends DomainException {

    protected ServiceUnavailableException(String code, String message) {
        super(code, message);
    }
}
