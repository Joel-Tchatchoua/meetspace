package com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

public class CancelUpcomingReservationsCommandHandler
        implements CommandHandler<CancelUpcomingReservationsCommand, CancelUpcomingReservationsResponse> {

    static final String ORGANIZER_DEACTIVATED = "Organizer deactivated";

    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public CancelUpcomingReservationsCommandHandler(ReservationRepository reservationRepository,
                                                    DomainEventPublisher eventPublisher, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public CancelUpcomingReservationsResponse handle(CancelUpcomingReservationsCommand command) {
        var now = clock.instant();
        var cancelled = reservationRepository.upcomingOrganizedBy(command.organizerId(), now).stream()
                .map(id -> cancel(id, command.administratorId(), now))
                .toList();
        return new CancelUpcomingReservationsResponse(command.organizerId(), cancelled);
    }

    private UUID cancel(ReservationId id, UUID administratorId, Instant now) {
        var reservation = reservationRepository.findById(id).orElseThrow(() -> new ReservationNotFoundException(id));
        reservation.cancelByAdministrator(administratorId, ORGANIZER_DEACTIVATED, now);
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return id.value();
    }
}
