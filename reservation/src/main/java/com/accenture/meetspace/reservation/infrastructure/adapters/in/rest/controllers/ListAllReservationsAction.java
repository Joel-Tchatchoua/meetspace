package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.all.ListAllReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.Period;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.ListAllReservationsApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@RestController
public class ListAllReservationsAction implements ListAllReservationsApi {

    private final QueryBus queryBus;

    public ListAllReservationsAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<PageResponse<ReservationSummary>> listAllReservations(UUID siteId, UUID roomId,
                                                                                Set<ReservationStatus> status,
                                                                                Instant from, Instant to,
                                                                                Pagination pagination) {
        return ResponseEntity.ok(queryBus.ask(new ListAllReservationsQuery(siteId, roomId, status,
                new Period(from, to), pagination)));
    }
}
