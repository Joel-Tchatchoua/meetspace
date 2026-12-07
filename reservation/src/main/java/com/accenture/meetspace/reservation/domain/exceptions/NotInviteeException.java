package com.accenture.meetspace.reservation.domain.exceptions;

import java.util.UUID;

public class NotInviteeException extends ReservationAccessDeniedException {

    public NotInviteeException(UUID userId) {
        super("NOT_INVITEE", "Only an invitee can respond, user " + userId + " is not invited");
    }
}
