package com.accenture.meetspace.room.domain.vo;

import com.accenture.meetspace.room.domain.enums.ReservationChangeKind;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ReservationChange(UUID reservationId, UUID roomId, Instant start, Instant end,
                                ReservationChangeKind kind, long sequence) {

    public ReservationChange {
        Objects.requireNonNull(reservationId, "reservationId");
        Objects.requireNonNull(roomId, "roomId");
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(kind, "kind");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("The end " + end + " must be after the start " + start);
        }
    }
}
