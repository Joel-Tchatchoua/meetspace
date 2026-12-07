package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class TransferToSelfException extends BusinessRuleViolationException {

    public TransferToSelfException() {
        super("TRANSFER_TO_SELF", "The organizer cannot transfer a reservation to themselves");
    }
}
