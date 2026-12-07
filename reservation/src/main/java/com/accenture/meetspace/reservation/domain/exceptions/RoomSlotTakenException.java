package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.BusinessRuleViolationException;

import java.util.UUID;

public class RoomSlotTakenException extends BusinessRuleViolationException {

    public RoomSlotTakenException(UUID roomId) {
        super("ROOM_SLOT_TAKEN", "Room " + roomId + " is already booked for this time");
    }
}
