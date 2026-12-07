package com.accenture.meetspace.room.application.usecases.command.schedule;

import java.util.UUID;

public record ApplyReservationChangeResponse(UUID reservationId, boolean applied) {
}
