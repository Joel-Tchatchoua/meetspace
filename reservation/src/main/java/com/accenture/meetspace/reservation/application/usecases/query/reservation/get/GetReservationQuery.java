package com.accenture.meetspace.reservation.application.usecases.query.reservation.get;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.Query;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.UUID;

public record GetReservationQuery(ReservationId reservationId, UUID viewerId, boolean asAdministrator)
        implements Query<ReservationView> {

    public GetReservationQuery {
        if (reservationId == null) {
            throw new InvalidQueryException("reservationId", "must not be null");
        }
        if (viewerId == null) {
            throw new InvalidQueryException("viewerId", "must not be null");
        }
    }
}
