package com.accenture.meetspace.reservation.application.usecases.command.transfer;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.exceptions.RoomNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;

import java.time.Clock;

public class TransferReservationCommandHandler
        implements CommandHandler<TransferReservationCommand, TransferReservationResponse> {

    private final ReservationRepository reservationRepository;
    private final RoomCatalog roomCatalog;
    private final InviteeResolver inviteeResolver;
    private final AvailabilityLookup availabilityLookup;
    private final DomainEventPublisher eventPublisher;
    private final BookingPolicy policy;
    private final Clock clock;

    public TransferReservationCommandHandler(ReservationRepository reservationRepository, RoomCatalog roomCatalog,
                                             InviteeResolver inviteeResolver, AvailabilityLookup availabilityLookup,
                                             DomainEventPublisher eventPublisher, BookingPolicy policy, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.roomCatalog = roomCatalog;
        this.inviteeResolver = inviteeResolver;
        this.availabilityLookup = availabilityLookup;
        this.eventPublisher = eventPublisher;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public TransferReservationResponse handle(TransferReservationCommand command) {
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.ensureCanBeTransferredBy(command.userId());
        var current = reservation.snapshot();
        var zone = current.bookedRoom().siteTimeZone();
        var newOrganizer = inviteeResolver.resolve(command.newOrganizerUsername());
        var newOrganizerAgenda = newOrganizer.exists()
                ? availabilityLookup.agendaOf(newOrganizer.userId(), current.id(),
                current.slot().localStart(zone).toLocalDate(), zone)
                : OrganizerAgenda.empty();
        var room = roomCatalog.findById(current.bookedRoom().roomId())
                .orElseThrow(() -> new RoomNotFoundException(current.bookedRoom().roomId()));
        reservation.transferTo(command.userId(), newOrganizer, newOrganizerAgenda, room, policy, clock.instant());
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new TransferReservationResponse(command.reservationId().value(), newOrganizer.userId());
    }
}
