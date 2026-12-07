package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.GetReservationApi;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class GetReservationAction implements GetReservationApi {

    private final ReservationReader reader;

    public GetReservationAction(ReservationReader reader) {
        this.reader = reader;
    }

    @Override
    public ResponseEntity<ReservationView> getReservation(UUID userId, Authentication authentication, UUID id) {
        return ResponseEntity.ok(reader.read(id, userId, authentication));
    }
}
