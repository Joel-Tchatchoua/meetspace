package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;

import java.time.Instant;

public record Period(Instant from, Instant to) {

    public static final Period ANY = new Period(null, null);

    public Period {
        if (from != null && to != null && !to.isAfter(from)) {
            throw new InvalidQueryException("to", "must be after from");
        }
    }
}
