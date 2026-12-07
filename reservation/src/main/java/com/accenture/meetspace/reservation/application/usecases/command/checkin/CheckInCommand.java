package com.accenture.meetspace.reservation.application.usecases.command.checkin;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record CheckInCommand(ReservationId reservationId, UUID userId) implements Command<CheckInResponse> {

    public CheckInCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(userId, "userId");
    }
}
