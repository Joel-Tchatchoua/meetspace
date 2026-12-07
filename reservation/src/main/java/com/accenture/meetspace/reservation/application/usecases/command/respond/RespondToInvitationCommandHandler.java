package com.accenture.meetspace.reservation.application.usecases.command.respond;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;

import java.time.Clock;

public class RespondToInvitationCommandHandler
        implements CommandHandler<RespondToInvitationCommand, RespondToInvitationResponse> {

    private final ReservationRepository reservationRepository;
    private final Clock clock;

    public RespondToInvitationCommandHandler(ReservationRepository reservationRepository, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.clock = clock;
    }

    @Override
    public RespondToInvitationResponse handle(RespondToInvitationCommand command) {
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.respond(command.userId(), command.response(), clock.instant());
        reservationRepository.save(reservation);
        return new RespondToInvitationResponse(command.reservationId().value(), command.response());
    }
}
