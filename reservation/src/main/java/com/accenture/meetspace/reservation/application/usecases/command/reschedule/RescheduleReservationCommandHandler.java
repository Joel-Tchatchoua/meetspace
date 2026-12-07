package com.accenture.meetspace.reservation.application.usecases.command.reschedule;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.exceptions.RoomNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;

import java.time.Clock;

public class RescheduleReservationCommandHandler
        implements CommandHandler<RescheduleReservationCommand, RescheduleReservationResponse> {

    private final ReservationRepository reservationRepository;
    private final RoomCatalog roomCatalog;
    private final InviteeResolver inviteeResolver;
    private final AvailabilityLookup availabilityLookup;
    private final DomainEventPublisher eventPublisher;
    private final BookingPolicy policy;
    private final Clock clock;

    public RescheduleReservationCommandHandler(ReservationRepository reservationRepository, RoomCatalog roomCatalog,
                                               InviteeResolver inviteeResolver, AvailabilityLookup availabilityLookup,
                                               DomainEventPublisher eventPublisher, BookingPolicy policy,
                                               Clock clock) {
        this.reservationRepository = reservationRepository;
        this.roomCatalog = roomCatalog;
        this.inviteeResolver = inviteeResolver;
        this.availabilityLookup = availabilityLookup;
        this.eventPublisher = eventPublisher;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public RescheduleReservationResponse handle(RescheduleReservationCommand command) {
        var now = clock.instant();
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.ensureCanBeRescheduledBy(command.userId(), now);
        var current = reservation.snapshot();
        var room = roomCatalog.findById(current.bookedRoom().roomId())
                .orElseThrow(() -> new RoomNotFoundException(current.bookedRoom().roomId()));
        var availability = availabilityLookup.forExistingReservation(current.id(), room.roomId(),
                current.organizerId(), command.date(), current.bookedRoom().siteTimeZone());
        reservation.reschedule(command.userId(), room, command.meeting(),
                inviteeResolver.resolveAll(command.inviteeUsernames()), availability, policy, now);
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new RescheduleReservationResponse(command.reservationId().value(), true);
    }
}
