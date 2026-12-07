package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import java.util.UUID;

public record BookedRoomView(UUID id, String code, String name) {
}
