package com.accenture.meetspace.reservation.domain.vo;

import java.util.Objects;
import java.util.UUID;

public record Cancellation(UUID cancelledBy, String reason) {

    public static final int REASON_MAX_LENGTH = 500;

    public Cancellation {
        Objects.requireNonNull(cancelledBy, "cancelledBy");
        if (reason != null && reason.length() > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("A cancellation reason holds at most " + REASON_MAX_LENGTH
                    + " characters");
        }
    }
}
