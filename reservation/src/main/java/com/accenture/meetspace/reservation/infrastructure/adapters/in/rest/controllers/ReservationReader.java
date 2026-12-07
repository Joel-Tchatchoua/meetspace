package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.GetReservationQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ReservationReader {

    private static final String ADMINISTRATOR = "ROLE_ADMIN";

    private final QueryBus queryBus;

    public ReservationReader(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    public ReservationView read(UUID reservationId, UUID userId, Authentication authentication) {
        return queryBus.ask(new GetReservationQuery(ReservationId.of(reservationId), userId,
                isAdministrator(authentication)));
    }

    public static boolean isAdministrator(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMINISTRATOR.equals(authority.getAuthority()));
    }
}
