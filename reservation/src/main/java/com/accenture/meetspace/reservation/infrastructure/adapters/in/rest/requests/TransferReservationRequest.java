package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests;

import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationCommand;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record TransferReservationRequest(@NotBlank String newOrganizerUsername) {

    public TransferReservationCommand toCommand(UUID reservationId, UUID userId) {
        return new TransferReservationCommand(ReservationId.of(reservationId), userId, newOrganizerUsername);
    }
}
