package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.DomainException;

public class RoomServiceUnavailableException extends DomainException {

    public RoomServiceUnavailableException() {
        super("ROOM_SERVICE_UNAVAILABLE", "The room catalog is not available");
    }
}
