package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.TransferReservationApi;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.TransferReservationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class TransferReservationAction implements TransferReservationApi {

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public TransferReservationAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> transferReservation(UUID userId, Authentication authentication, UUID id,
                                                               TransferReservationRequest request) {
        commandBus.dispatch(request.toCommand(id, userId));
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
