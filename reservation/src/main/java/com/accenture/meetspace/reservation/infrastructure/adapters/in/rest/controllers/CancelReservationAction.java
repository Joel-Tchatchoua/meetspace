package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.CancelReservationApi;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.CancelReservationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class CancelReservationAction implements CancelReservationApi {

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public CancelReservationAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> cancelReservation(UUID userId, Authentication authentication, UUID id,
                                                             CancelReservationRequest request) {
        var cancellation = request == null ? CancelReservationRequest.WITHOUT_REASON : request;
        commandBus.dispatch(cancellation.toCommand(id, userId, ReservationReader.isAdministrator(authentication)));
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
