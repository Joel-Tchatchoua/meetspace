package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class CapacityExceededException extends BusinessRuleViolationException {

    public CapacityExceededException(int attendees, int capacity) {
        super("CAPACITY_EXCEEDED", "The room holds " + capacity + " people, the meeting has " + attendees);
    }
}
