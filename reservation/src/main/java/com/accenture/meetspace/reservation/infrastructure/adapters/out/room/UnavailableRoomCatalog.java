package com.accenture.meetspace.reservation.infrastructure.adapters.out.room;

import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.domain.exceptions.RoomServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;

import java.util.Optional;
import java.util.UUID;

public class UnavailableRoomCatalog implements RoomCatalog {

    @Override
    public Optional<RoomDetails> findById(UUID roomId) {
        throw new RoomServiceUnavailableException();
    }
}
