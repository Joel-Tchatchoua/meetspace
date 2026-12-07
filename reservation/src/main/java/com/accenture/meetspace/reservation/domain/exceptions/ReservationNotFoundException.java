package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.NotFoundException;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

public class ReservationNotFoundException extends NotFoundException {

    public ReservationNotFoundException(ReservationId reservationId) {
        super("RESERVATION_NOT_FOUND", "Reservation " + reservationId.value() + " not found");
    }
}
