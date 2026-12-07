package com.accenture.meetspace.reservation.domain.vo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record CheckIn(UUID checkedInBy, Instant checkedInAt) {

    public CheckIn {
        Objects.requireNonNull(checkedInBy, "checkedInBy");
        Objects.requireNonNull(checkedInAt, "checkedInAt");
    }
}
