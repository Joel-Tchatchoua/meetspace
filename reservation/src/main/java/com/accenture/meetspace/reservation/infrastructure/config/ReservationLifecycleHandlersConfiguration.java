package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandHandlerRegistration;
import com.accenture.meetspace.bootstrap.application.query.QueryHandlerRegistration;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsResponse;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommand;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowResponse;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQueryHandler;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class ReservationLifecycleHandlersConfiguration {

    @Bean
    CommandHandlerRegistration<ReleaseNoShowCommand, ReleaseNoShowResponse> releaseNoShow(
            ReservationRepository reservationRepository, DomainEventPublisher eventPublisher, CheckInPolicy policy,
            Clock clock) {
        return new CommandHandlerRegistration<>(ReleaseNoShowCommand.class,
                new ReleaseNoShowCommandHandler(reservationRepository, eventPublisher, policy, clock));
    }

    @Bean
    CommandHandlerRegistration<CompleteReservationCommand, CompleteReservationResponse> completeReservation(
            ReservationRepository reservationRepository, DomainEventPublisher eventPublisher, Clock clock) {
        return new CommandHandlerRegistration<>(CompleteReservationCommand.class,
                new CompleteReservationCommandHandler(reservationRepository, eventPublisher, clock));
    }

    @Bean
    CommandHandlerRegistration<CancelUpcomingReservationsCommand, CancelUpcomingReservationsResponse>
    cancelUpcomingReservations(ReservationRepository reservationRepository, DomainEventPublisher eventPublisher,
                               Clock clock) {
        return new CommandHandlerRegistration<>(CancelUpcomingReservationsCommand.class,
                new CancelUpcomingReservationsCommandHandler(reservationRepository, eventPublisher, clock));
    }

    @Bean
    QueryHandlerRegistration<FindNoShowCandidatesQuery, List<ReservationId>> findNoShowCandidates(
            ReservationRepository reservationRepository, CheckInPolicy policy, Clock clock) {
        return new QueryHandlerRegistration<>(FindNoShowCandidatesQuery.class,
                new FindNoShowCandidatesQueryHandler(reservationRepository, policy, clock));
    }

    @Bean
    QueryHandlerRegistration<FindCompletionCandidatesQuery, List<ReservationId>> findCompletionCandidates(
            ReservationRepository reservationRepository, Clock clock) {
        return new QueryHandlerRegistration<>(FindCompletionCandidatesQuery.class,
                new FindCompletionCandidatesQueryHandler(reservationRepository, clock));
    }
}
