package com.accenture.meetspace.reservation.domain.enums;

public enum ReservationStatus {
    CONFIRMED,
    CHECKED_IN,
    COMPLETED,
    CANCELLED,
    NO_SHOW;

    public boolean occupiesRoom() {
        return this == CONFIRMED || this == CHECKED_IN;
    }

    public boolean isCancelled() {
        return this == CANCELLED;
    }
}
