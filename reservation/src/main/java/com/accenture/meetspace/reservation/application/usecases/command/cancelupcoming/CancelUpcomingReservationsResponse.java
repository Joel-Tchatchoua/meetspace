package com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming;

import java.util.List;
import java.util.UUID;

public record CancelUpcomingReservationsResponse(UUID organizerId, List<UUID> cancelledReservationIds) {

    public CancelUpcomingReservationsResponse {
        cancelledReservationIds = List.copyOf(cancelledReservationIds);
    }
}
