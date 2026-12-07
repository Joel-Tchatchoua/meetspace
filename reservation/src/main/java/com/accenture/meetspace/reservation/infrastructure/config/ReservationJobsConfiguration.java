package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.usecases.command.complete.CompleteReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.release.ReleaseNoShowCommand;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.completion.FindCompletionCandidatesQuery;
import com.accenture.meetspace.reservation.application.usecases.query.candidates.noshow.FindNoShowCandidatesQuery;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.scheduling.ReservationTransitionJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "meetspace.reservation.jobs.enabled", matchIfMissing = true)
public class ReservationJobsConfiguration {

    @Bean
    ReservationTransitionJob noShowReleaseJob(QueryBus queryBus, CommandBus commandBus,
                                              ReservationProperties properties) {
        return new ReservationTransitionJob("No-show release", queryBus, commandBus,
                () -> new FindNoShowCandidatesQuery(properties.jobs().batchSize()), ReleaseNoShowCommand::new);
    }

    @Bean
    ReservationTransitionJob completionJob(QueryBus queryBus, CommandBus commandBus,
                                           ReservationProperties properties) {
        return new ReservationTransitionJob("Completion", queryBus, commandBus,
                () -> new FindCompletionCandidatesQuery(properties.jobs().batchSize()),
                CompleteReservationCommand::new);
    }

    @Bean
    SchedulingConfigurer reservationJobsSchedule(ReservationTransitionJob noShowReleaseJob,
                                                 ReservationTransitionJob completionJob,
                                                 ReservationProperties properties) {
        return (ScheduledTaskRegistrar registrar) -> {
            registrar.addCronTask(noShowReleaseJob, properties.jobs().noShowCron());
            registrar.addCronTask(completionJob, properties.jobs().completionCron());
        };
    }
}
