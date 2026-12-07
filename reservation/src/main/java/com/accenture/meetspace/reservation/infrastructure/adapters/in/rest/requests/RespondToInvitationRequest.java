package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests;

import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommand;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record RespondToInvitationRequest(@NotNull AttendeeResponse response) {

    public RespondToInvitationCommand toCommand(UUID reservationId, UUID userId) {
        return new RespondToInvitationCommand(ReservationId.of(reservationId), userId, response);
    }
}
