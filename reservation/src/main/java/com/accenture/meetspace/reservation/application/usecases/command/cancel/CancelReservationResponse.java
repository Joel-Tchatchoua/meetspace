package com.accenture.meetspace.reservation.application.usecases.command.cancel;

import java.util.UUID;

public record CancelReservationResponse(UUID reservationId, boolean cancelled) {
}
