package com.accenture.meetspace.reservation.application.usecases.query.candidates.completion;

import com.accenture.meetspace.bootstrap.application.query.Query;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.util.List;

public record FindCompletionCandidatesQuery(int limit) implements Query<List<ReservationId>> {

    public FindCompletionCandidatesQuery {
        if (limit < 1) {
            throw new IllegalArgumentException("The limit must be at least 1, got " + limit);
        }
    }
}
