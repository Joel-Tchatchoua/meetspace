package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import java.util.UUID;

public record ParticipantView(UUID userId, String username) {
}
