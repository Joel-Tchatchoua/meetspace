package com.accenture.meetspace.room.units.stubs;

import com.accenture.meetspace.room.application.port.out.repository.RoomBookingRepository;
import com.accenture.meetspace.room.domain.entities.RoomBooking;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class InMemoryRoomBookingRepository implements RoomBookingRepository {

    private final Map<UUID, RoomBooking.Snapshot> bookings = new LinkedHashMap<>();
    private int saves;

    @Override
    public Optional<RoomBooking> findByReservationId(UUID reservationId) {
        return stored(reservationId).map(RoomBooking::restore);
    }

    @Override
    public void save(RoomBooking booking) {
        var snapshot = booking.snapshot();
        bookings.put(snapshot.reservationId(), snapshot);
        saves++;
    }

    public Optional<RoomBooking.Snapshot> stored(UUID reservationId) {
        return Optional.ofNullable(bookings.get(reservationId));
    }

    public int saves() {
        return saves;
    }
}
