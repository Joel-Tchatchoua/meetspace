package com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.time.Clock;
import java.util.List;

public class FindNoShowCandidatesQueryHandler
        implements QueryHandler<FindNoShowCandidatesQuery, List<ReservationId>> {

    private final ReservationRepository reservationRepository;
    private final CheckInPolicy policy;
    private final Clock clock;

    public FindNoShowCandidatesQueryHandler(ReservationRepository reservationRepository, CheckInPolicy policy,
                                            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public List<ReservationId> handle(FindNoShowCandidatesQuery query) {
        return reservationRepository.confirmedStartedBefore(policy.closedForMeetingsStartedBefore(clock.instant()),
                query.limit());
    }
}
