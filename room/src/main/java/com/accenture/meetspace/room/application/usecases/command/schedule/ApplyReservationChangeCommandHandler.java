package com.accenture.meetspace.room.application.usecases.command.schedule;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.room.application.port.out.repository.RoomBookingRepository;
import com.accenture.meetspace.room.domain.entities.RoomBooking;

public class ApplyReservationChangeCommandHandler
        implements CommandHandler<ApplyReservationChangeCommand, ApplyReservationChangeResponse> {

    private final RoomBookingRepository bookingRepository;

    public ApplyReservationChangeCommandHandler(RoomBookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Override
    public ApplyReservationChangeResponse handle(ApplyReservationChangeCommand command) {
        var change = command.change();
        var existing = bookingRepository.findByReservationId(change.reservationId());
        var applied = existing.map(booking -> booking.apply(change)).orElse(true);
        if (applied) {
            bookingRepository.save(existing.orElseGet(() -> RoomBooking.track(change)));
        }
        return new ApplyReservationChangeResponse(change.reservationId(), applied);
    }
}
