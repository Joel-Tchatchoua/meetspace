package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.RescheduleReservationApi;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.RescheduleReservationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class RescheduleReservationAction implements RescheduleReservationApi {

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public RescheduleReservationAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> rescheduleReservation(UUID userId, Authentication authentication, UUID id,
                                                                 RescheduleReservationRequest request) {
        commandBus.dispatch(request.toCommand(id, userId));
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
