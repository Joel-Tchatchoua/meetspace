package com.accenture.meetspace.reservation.application.usecases.query.candidates.completion;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.time.Clock;
import java.util.List;

public class FindCompletionCandidatesQueryHandler
        implements QueryHandler<FindCompletionCandidatesQuery, List<ReservationId>> {

    private final ReservationRepository reservationRepository;
    private final Clock clock;

    public FindCompletionCandidatesQueryHandler(ReservationRepository reservationRepository, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.clock = clock;
    }

    @Override
    public List<ReservationId> handle(FindCompletionCandidatesQuery query) {
        return reservationRepository.checkedInEndedBy(clock.instant(), query.limit());
    }
}
