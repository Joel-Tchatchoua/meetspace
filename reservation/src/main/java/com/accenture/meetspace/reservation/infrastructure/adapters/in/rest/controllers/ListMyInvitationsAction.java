package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.InvitationSummary;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.ListMyInvitationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.Period;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api.ListMyInvitationsApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@RestController
public class ListMyInvitationsAction implements ListMyInvitationsApi {

    private final QueryBus queryBus;

    public ListMyInvitationsAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<PageResponse<InvitationSummary>> listMyInvitations(UUID userId,
                                                                            Set<AttendeeResponse> response,
                                                                            Set<ReservationStatus> status,
                                                                            Instant from, Instant to,
                                                                            Pagination pagination) {
        return ResponseEntity.ok(queryBus.ask(new ListMyInvitationsQuery(userId, response, status,
                new Period(from, to), pagination)));
    }
}
