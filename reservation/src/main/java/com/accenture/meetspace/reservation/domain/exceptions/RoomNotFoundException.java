package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.NotFoundException;

import java.util.UUID;

public class RoomNotFoundException extends NotFoundException {

    public RoomNotFoundException(UUID roomId) {
        super("ROOM_NOT_FOUND", "Room " + roomId + " not found");
    }
}
