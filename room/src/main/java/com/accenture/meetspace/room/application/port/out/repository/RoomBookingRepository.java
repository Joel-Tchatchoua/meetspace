package com.accenture.meetspace.room.application.port.out.repository;

import com.accenture.meetspace.room.domain.entities.RoomBooking;

import java.util.Optional;
import java.util.UUID;

public interface RoomBookingRepository {

    Optional<RoomBooking> findByReservationId(UUID reservationId);

    void save(RoomBooking booking);
}
