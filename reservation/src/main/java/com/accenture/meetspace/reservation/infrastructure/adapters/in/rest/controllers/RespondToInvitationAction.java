package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.RespondToInvitationApi;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.RespondToInvitationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class RespondToInvitationAction implements RespondToInvitationApi {

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public RespondToInvitationAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> respondToInvitation(UUID userId, Authentication authentication, UUID id,
                                                               RespondToInvitationRequest request) {
        commandBus.dispatch(request.toCommand(id, userId));
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
