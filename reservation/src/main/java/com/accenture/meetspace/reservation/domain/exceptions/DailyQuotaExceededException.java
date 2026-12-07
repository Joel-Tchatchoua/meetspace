package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

public class DailyQuotaExceededException extends BusinessRuleViolationException {

    public DailyQuotaExceededException(int quota) {
        super("DAILY_QUOTA_EXCEEDED", "No more than " + quota + " reservations can be organized on the same day");
    }
}
