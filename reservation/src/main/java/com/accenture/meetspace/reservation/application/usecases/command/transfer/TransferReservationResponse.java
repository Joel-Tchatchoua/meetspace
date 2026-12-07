package com.accenture.meetspace.reservation.application.usecases.command.transfer;

import java.util.UUID;

public record TransferReservationResponse(UUID reservationId, UUID newOrganizerId) {
}
