package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests;

import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.domain.vo.Cancellation;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CancelReservationRequest(@Size(max = Cancellation.REASON_MAX_LENGTH) String reason) {

    public static final CancelReservationRequest WITHOUT_REASON = new CancelReservationRequest(null);

    public CancelReservationCommand toCommand(UUID reservationId, UUID userId, boolean byAdministrator) {
        return new CancelReservationCommand(ReservationId.of(reservationId), userId, byAdministrator, reason);
    }
}
