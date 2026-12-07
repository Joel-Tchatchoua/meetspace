package com.accenture.meetspace.reservation.application.usecases.command.book;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.exceptions.RoomNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;

import java.time.Clock;

public class BookReservationCommandHandler implements CommandHandler<BookReservationCommand, BookReservationResponse> {

    private final RoomCatalog roomCatalog;
    private final InviteeResolver inviteeResolver;
    private final AvailabilityLookup availabilityLookup;
    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final BookingPolicy policy;
    private final Clock clock;

    public BookReservationCommandHandler(RoomCatalog roomCatalog, InviteeResolver inviteeResolver,
                                         AvailabilityLookup availabilityLookup,
                                         ReservationRepository reservationRepository,
                                         DomainEventPublisher eventPublisher, BookingPolicy policy, Clock clock) {
        this.roomCatalog = roomCatalog;
        this.inviteeResolver = inviteeResolver;
        this.availabilityLookup = availabilityLookup;
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public BookReservationResponse handle(BookReservationCommand command) {
        var room = roomCatalog.findById(command.roomId())
                .orElseThrow(() -> new RoomNotFoundException(command.roomId()));
        var availability = availabilityLookup.forNewReservation(room.roomId(), command.organizerId(), command.date(),
                room.timeZone());
        var reservation = Reservation.book(command.reservationId(), command.organizerId(), room, command.meeting(),
                inviteeResolver.resolveAll(command.inviteeUsernames()), availability, policy, clock.instant());
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new BookReservationResponse(command.reservationId().value(), true);
    }
}
