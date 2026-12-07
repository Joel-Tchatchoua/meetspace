package com.accenture.meetspace.reservation.application.usecases.command.cancel;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record CancelReservationCommand(ReservationId reservationId, UUID userId, boolean byAdministrator,
                                       String reason) implements Command<CancelReservationResponse> {

    public CancelReservationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(userId, "userId");
        reason = reason == null || reason.isBlank() ? null : reason.strip();
        if (reason != null && reason.length() > Cancellation.REASON_MAX_LENGTH) {
            throw new InvalidCommandException("reason",
                    "must hold at most " + Cancellation.REASON_MAX_LENGTH + " characters");
        }
    }
}
