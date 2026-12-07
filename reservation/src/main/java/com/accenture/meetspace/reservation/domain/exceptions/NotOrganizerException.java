package com.accenture.meetspace.reservation.domain.exceptions;

import java.util.UUID;

public class NotOrganizerException extends ReservationAccessDeniedException {

    public NotOrganizerException(UUID userId) {
        super("NOT_ORGANIZER", "Only the organizer can do this, user " + userId + " is not the organizer");
    }
}
