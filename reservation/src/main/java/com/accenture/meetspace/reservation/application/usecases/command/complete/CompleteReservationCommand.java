package com.accenture.meetspace.reservation.application.usecases.command.complete;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record CompleteReservationCommand(ReservationId reservationId) implements Command<CompleteReservationResponse> {

    public CompleteReservationCommand {
        requireNonNull(reservationId, "reservationId");
    }
}
