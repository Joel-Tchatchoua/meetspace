package com.accenture.meetspace.reservation.application.usecases.command.release;

import java.util.UUID;

public record ReleaseNoShowResponse(UUID reservationId, boolean released) {
}
