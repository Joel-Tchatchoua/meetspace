package com.accenture.meetspace.reservation.application.usecases.command.complete;

import java.util.UUID;

public record CompleteReservationResponse(UUID reservationId, boolean completed) {
}
