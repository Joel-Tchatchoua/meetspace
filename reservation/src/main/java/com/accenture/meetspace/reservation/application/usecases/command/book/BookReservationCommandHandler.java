package com.accenture.meetspace.reservation.application.usecases.command.book;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.exceptions.RoomNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.Clock;
import java.util.List;

public class BookReservationCommandHandler implements CommandHandler<BookReservationCommand, BookReservationResponse> {

    private final RoomCatalog roomCatalog;
    private final UserDirectory userDirectory;
    private final ReservationRepository reservationRepository;
    private final DomainEventPublisher eventPublisher;
    private final BookingPolicy policy;
    private final Clock clock;

    public BookReservationCommandHandler(RoomCatalog roomCatalog, UserDirectory userDirectory,
                                         ReservationRepository reservationRepository,
                                         DomainEventPublisher eventPublisher, BookingPolicy policy, Clock clock) {
        this.roomCatalog = roomCatalog;
        this.userDirectory = userDirectory;
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public BookReservationResponse handle(BookReservationCommand command) {
        var room = roomCatalog.findById(command.roomId())
                .orElseThrow(() -> new RoomNotFoundException(command.roomId()));
        var reservation = Reservation.book(command.reservationId(), command.organizerId(), room, command.meeting(),
                invitees(command), availability(command, room), policy, clock.instant());
        reservationRepository.save(reservation);
        eventPublisher.publish(reservation.pullDomainEvents());
        return new BookReservationResponse(command.reservationId().value(), true);
    }

    private List<Invitee> invitees(BookReservationCommand command) {
        return command.inviteeUsernames().stream()
                .map(username -> userDirectory.findByUsername(username).orElseGet(() -> Invitee.unknown(username)))
                .toList();
    }

    private Availability availability(BookReservationCommand command, RoomDetails room) {
        var day = TimeSlot.wholeDay(command.date(), room.timeZone());
        return new Availability(reservationRepository.roomAgenda(room.roomId(), day),
                reservationRepository.agendaOf(command.organizerId(), day));
    }
}
