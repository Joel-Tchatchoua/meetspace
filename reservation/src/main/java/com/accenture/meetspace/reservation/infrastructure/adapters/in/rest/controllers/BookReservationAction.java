package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.BookReservationApi;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.BookReservationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

@RestController
public class BookReservationAction implements BookReservationApi {

    private static final String RESERVATION_PATH = "/api/v1/reservations/{id}";

    private final CommandBus commandBus;
    private final ReservationReader reader;

    public BookReservationAction(CommandBus commandBus, ReservationReader reader) {
        this.commandBus = commandBus;
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> bookReservation(UUID userId, Authentication authentication,
                                                           BookReservationRequest request) {
        var reservationId = commandBus.dispatch(request.toCommand(userId)).reservationId();
        var location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(RESERVATION_PATH)
                .buildAndExpand(reservationId)
                .toUri();
        return ResponseEntity.created(location).body(reader.read(reservationId, userId, authentication));
    }
}
