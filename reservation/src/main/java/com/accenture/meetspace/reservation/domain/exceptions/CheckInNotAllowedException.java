package com.accenture.meetspace.reservation.domain.exceptions;

import java.util.UUID;

public class CheckInNotAllowedException extends ReservationAccessDeniedException {

    public CheckInNotAllowedException(UUID userId) {
        super("CHECK_IN_NOT_ALLOWED", "Only the organizer or an attendee who accepted can check in, user " + userId + " cannot");
    }
}
