package com.accenture.meetspace.reservation.application.usecases.command.transfer;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;
import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNotBlank;

public record TransferReservationCommand(ReservationId reservationId, UUID userId, String newOrganizerUsername)
        implements Command<TransferReservationResponse> {

    public TransferReservationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(userId, "userId");
        requireNotBlank(newOrganizerUsername, "newOrganizerUsername");
    }
}
