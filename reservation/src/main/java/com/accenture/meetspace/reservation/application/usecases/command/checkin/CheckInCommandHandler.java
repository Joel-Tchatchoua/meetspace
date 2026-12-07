package com.accenture.meetspace.reservation.application.usecases.command.checkin;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;

import java.time.Clock;

public class CheckInCommandHandler implements CommandHandler<CheckInCommand, CheckInResponse> {

    private final ReservationRepository reservationRepository;
    private final CheckInPolicy policy;
    private final Clock clock;

    public CheckInCommandHandler(ReservationRepository reservationRepository, CheckInPolicy policy, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public CheckInResponse handle(CheckInCommand command) {
        var now = clock.instant();
        var reservation = reservationRepository.findById(command.reservationId())
                .orElseThrow(() -> new ReservationNotFoundException(command.reservationId()));
        reservation.checkIn(command.userId(), policy, now);
        reservationRepository.save(reservation);
        return new CheckInResponse(command.reservationId().value(), now);
    }
}
