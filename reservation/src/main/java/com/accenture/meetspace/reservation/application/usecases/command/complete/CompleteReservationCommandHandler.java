package com.accenture.meetspace.reservation.application.usecases.command.complete;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;

import java.time.Clock;

public class CompleteReservationCommandHandler
        implements CommandHandler<CompleteReservationCommand, CompleteReservationResponse> {

    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public CompleteReservationCommandHandler(ReservationRepository reservationRepository,
                                             DomainEventPublisher eventPublisher, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public CompleteReservationResponse handle(CompleteReservationCommand command) {
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.complete(clock.instant());
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new CompleteReservationResponse(command.reservationId().value(), true);
    }
}
