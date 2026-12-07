package com.accenture.meetspace.reservation.application.usecases.command.reschedule;

import java.util.UUID;

public record RescheduleReservationResponse(UUID reservationId, boolean rescheduled) {
}
