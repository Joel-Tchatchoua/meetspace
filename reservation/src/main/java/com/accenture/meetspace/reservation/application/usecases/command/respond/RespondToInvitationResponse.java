package com.accenture.meetspace.reservation.application.usecases.command.respond;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;

import java.util.UUID;

public record RespondToInvitationResponse(UUID reservationId, AttendeeResponse response) {
}
