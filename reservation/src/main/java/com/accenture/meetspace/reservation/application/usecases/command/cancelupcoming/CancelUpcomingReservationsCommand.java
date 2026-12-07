package com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming;

import com.accenture.meetspace.bootstrap.application.command.Command;

import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record CancelUpcomingReservationsCommand(UUID organizerId, UUID administratorId)
        implements Command<CancelUpcomingReservationsResponse> {

    public CancelUpcomingReservationsCommand {
        requireNonNull(organizerId, "organizerId");
        requireNonNull(administratorId, "administratorId");
    }
}
