package com.accenture.meetspace.reservation.domain.vo;

import com.accenture.meetspace.bootstrap.domain.Id;

import java.util.UUID;

public final class ReservationId extends Id {

    private ReservationId(UUID value) {
        super(value);
    }

    public static ReservationId generate() {
        return new ReservationId(randomValue());
    }

    public static ReservationId of(UUID value) {
        return new ReservationId(value);
    }
}
