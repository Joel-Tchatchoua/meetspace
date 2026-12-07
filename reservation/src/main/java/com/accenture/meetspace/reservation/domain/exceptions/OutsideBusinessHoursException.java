package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.LocalTime;

public class OutsideBusinessHoursException extends BusinessRuleViolationException {

    public OutsideBusinessHoursException(LocalTime opensAt, LocalTime closesAt) {
        super("OUTSIDE_BUSINESS_HOURS", "The meeting must be between " + opensAt + " and " + closesAt);
    }
}
