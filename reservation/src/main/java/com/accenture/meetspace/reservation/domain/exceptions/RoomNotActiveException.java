package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.util.UUID;

public class RoomNotActiveException extends BusinessRuleViolationException {

    public RoomNotActiveException(UUID roomId) {
        super("ROOM_NOT_ACTIVE", "Room " + roomId + " is not active");
    }
}
