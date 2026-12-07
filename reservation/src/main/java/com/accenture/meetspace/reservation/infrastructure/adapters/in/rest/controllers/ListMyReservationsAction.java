package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.mine.ListMyReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.Period;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.ListMyReservationsApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@RestController
public class ListMyReservationsAction implements ListMyReservationsApi {

    private final QueryBus queryBus;

    public ListMyReservationsAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<PageResponse<ReservationSummary>> listMyReservations(UUID userId,
                                                                               Set<ReservationStatus> status,
                                                                               Instant from, Instant to,
                                                                               Pagination pagination) {
        return ResponseEntity.ok(queryBus.ask(new ListMyReservationsQuery(userId, status, new Period(from, to),
                pagination)));
    }
}
