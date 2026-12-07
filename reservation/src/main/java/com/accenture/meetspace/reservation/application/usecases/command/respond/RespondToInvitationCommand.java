package com.accenture.meetspace.reservation.application.usecases.command.respond;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record RespondToInvitationCommand(ReservationId reservationId, UUID userId, AttendeeResponse response)
        implements Command<RespondToInvitationResponse> {

    public RespondToInvitationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(userId, "userId");
        requireNonNull(response, "response");
        if (response == AttendeeResponse.INVITED) {
            throw new InvalidCommandException("response", "must be ACCEPTED or DECLINED");
        }
    }
}
