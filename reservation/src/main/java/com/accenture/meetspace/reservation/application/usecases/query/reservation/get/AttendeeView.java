package com.accenture.meetspace.reservation.application.usecases.query.reservation.get;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;

import java.util.UUID;

public record AttendeeView(UUID userId, String username, AttendeeResponse response) {
}
