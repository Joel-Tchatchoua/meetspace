package com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow;

import com.accenture.meetspace.bootstrap.application.query.Query;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.List;

public record FindNoShowCandidatesQuery(int limit) implements Query<List<ReservationId>> {

    public FindNoShowCandidatesQuery {
        if (limit < 1) {
            throw new IllegalArgumentException("The limit must be at least 1, got " + limit);
        }
    }
}
