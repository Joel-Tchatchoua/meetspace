package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.CheckInApi;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class CheckInAction implements CheckInApi {

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public CheckInAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> checkIn(UUID userId, Authentication authentication, UUID id) {
        commandBus.dispatch(new CheckInCommand(ReservationId.of(id), userId));
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
