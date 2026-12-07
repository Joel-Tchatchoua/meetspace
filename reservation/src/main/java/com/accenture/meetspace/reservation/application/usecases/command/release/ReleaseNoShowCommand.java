package com.accenture.meetspace.reservation.application.usecases.command.release;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record ReleaseNoShowCommand(ReservationId reservationId) implements Command<ReleaseNoShowResponse> {

    public ReleaseNoShowCommand {
        requireNonNull(reservationId, "reservationId");
    }
}
