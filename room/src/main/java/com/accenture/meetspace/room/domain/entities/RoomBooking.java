package com.accenture.meetspace.room.domain.entities;

import com.accenture.meetspace.room.domain.enums.ReservationChangeKind;
import com.accenture.meetspace.room.domain.vo.ReservationChange;

import java.time.Instant;
import java.util.UUID;

public final class RoomBooking {

    public record Snapshot(UUID reservationId, UUID roomId, Instant start, Instant end, boolean active,
                           long lastSequence) {
    }

    private final UUID reservationId;
    private UUID roomId;
    private Instant start;
    private Instant end;
    private boolean active;
    private long lastSequence;

    private RoomBooking(Snapshot snapshot) {
        this.reservationId = snapshot.reservationId();
        this.roomId = snapshot.roomId();
        this.start = snapshot.start();
        this.end = snapshot.end();
        this.active = snapshot.active();
        this.lastSequence = snapshot.lastSequence();
    }

    public static RoomBooking track(ReservationChange change) {
        return new RoomBooking(new Snapshot(change.reservationId(), change.roomId(), change.start(), change.end(),
                change.kind() != ReservationChangeKind.RELEASED, change.sequence()));
    }

    public static RoomBooking restore(Snapshot snapshot) {
        return new RoomBooking(snapshot);
    }

    public boolean apply(ReservationChange change) {
        if (!reservationId.equals(change.reservationId())) {
            throw new IllegalArgumentException("Change of reservation " + change.reservationId()
                    + " applied to the booking of reservation " + reservationId);
        }
        if (change.sequence() <= lastSequence) {
            return false;
        }
        switch (change.kind()) {
            case BOOKED -> occupy(change);
            case RESCHEDULED, TRANSFERRED -> moveTo(change);
            case RELEASED -> active = false;
        }
        lastSequence = change.sequence();
        return true;
    }

    public Snapshot snapshot() {
        return new Snapshot(reservationId, roomId, start, end, active, lastSequence);
    }

    private void occupy(ReservationChange change) {
        moveTo(change);
        active = true;
    }

    private void moveTo(ReservationChange change) {
        roomId = change.roomId();
        start = change.start();
        end = change.end();
    }
}
