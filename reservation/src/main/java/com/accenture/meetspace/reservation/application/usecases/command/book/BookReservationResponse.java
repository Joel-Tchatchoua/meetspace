package com.accenture.meetspace.reservation.application.usecases.command.book;

import java.util.UUID;

public record BookReservationResponse(UUID reservationId, boolean booked) {
}
