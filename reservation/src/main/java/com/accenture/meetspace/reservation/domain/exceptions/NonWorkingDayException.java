package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.time.DayOfWeek;

public class NonWorkingDayException extends BusinessRuleViolationException {

    public NonWorkingDayException(DayOfWeek day) {
        super("NON_WORKING_DAY", "Meetings cannot be booked on " + day);
    }
}
