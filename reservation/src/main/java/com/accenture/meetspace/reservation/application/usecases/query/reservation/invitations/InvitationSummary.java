package com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations;

import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;

public record InvitationSummary(ReservationSummary reservation, AttendeeResponse myResponse) {
}
