package com.accenture.meetspace.reservation.application.usecases.command.release;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;

import java.time.Clock;

public class ReleaseNoShowCommandHandler implements CommandHandler<ReleaseNoShowCommand, ReleaseNoShowResponse> {

    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final CheckInPolicy policy;
    private final Clock clock;

    public ReleaseNoShowCommandHandler(ReservationRepository reservationRepository,
                                       DomainEventPublisher eventPublisher, CheckInPolicy policy, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public ReleaseNoShowResponse handle(ReleaseNoShowCommand command) {
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.releaseAsNoShow(policy, clock.instant());
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new ReleaseNoShowResponse(command.reservationId().value(), true);
    }
}
