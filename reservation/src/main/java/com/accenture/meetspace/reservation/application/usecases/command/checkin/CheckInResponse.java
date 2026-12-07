package com.accenture.meetspace.reservation.application.usecases.command.checkin;

import java.time.Instant;
import java.util.UUID;

public record CheckInResponse(UUID reservationId, Instant checkedInAt) {
}
