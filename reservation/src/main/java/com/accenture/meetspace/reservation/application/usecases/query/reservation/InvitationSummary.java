package com.accenture.meetspace.reservation.application.usecases.query.reservation;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;

public record InvitationSummary(ReservationSummary reservation, AttendeeResponse myResponse) {
}
