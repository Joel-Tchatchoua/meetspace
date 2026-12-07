package com.accenture.meetspace.reservation.application.usecases.command.cancel;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;

import java.time.Clock;

public class CancelReservationCommandHandler
        implements CommandHandler<CancelReservationCommand, CancelReservationResponse> {

    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public CancelReservationCommandHandler(ReservationRepository reservationRepository,
                                           DomainEventPublisher eventPublisher, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public CancelReservationResponse handle(CancelReservationCommand command) {
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        if (command.byAdministrator()) {
            reservation.cancelByAdministrator(command.userId(), command.reason(), clock.instant());
        } else {
            reservation.cancelByOrganizer(command.userId(), command.reason(), clock.instant());
        }
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new CancelReservationResponse(command.reservationId().value(), true);
    }
}
