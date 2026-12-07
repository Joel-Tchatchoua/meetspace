package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public record LocalizedInstant(Instant utc, LocalDateTime local) {

    static LocalizedInstant of(Instant instant, ZoneId zone) {
        return new LocalizedInstant(instant, LocalDateTime.ofInstant(instant, zone));
    }
}
