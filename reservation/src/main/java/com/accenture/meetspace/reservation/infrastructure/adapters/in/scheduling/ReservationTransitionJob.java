package com.accenture.meetspace.reservation.infrastructure.adapters.in.scheduling;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.application.command.ConcurrentUpdateException;
import com.accenture.meetspace.bootstrap.application.query.Query;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.bootstrap.domain.DomainException;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public final class ReservationTransitionJob implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReservationTransitionJob.class);

    private final String name;
    private final QueryBus queryBus;
    private final CommandBus commandBus;
    private final Supplier<Query<List<ReservationId>>> candidates;
    private final Function<ReservationId, Command<?>> transition;

    public ReservationTransitionJob(String name, QueryBus queryBus, CommandBus commandBus,
                                    Supplier<Query<List<ReservationId>>> candidates,
                                    Function<ReservationId, Command<?>> transition) {
        this.name = name;
        this.queryBus = queryBus;
        this.commandBus = commandBus;
        this.candidates = candidates;
        this.transition = transition;
    }

    @Override
    public void run() {
        runOnce();
    }

    public int runOnce() {
        var transitioned = 0;
        for (var reservationId : queryBus.ask(candidates.get())) {
            if (transition(reservationId)) {
                transitioned++;
            }
        }
        if (transitioned > 0) {
            LOGGER.info("{}: {} reservation(s) transitioned", name, transitioned);
        }
        return transitioned;
    }

    private boolean transition(ReservationId reservationId) {
        try {
            commandBus.dispatch(transition.apply(reservationId));
            return true;
        } catch (DomainException | ConcurrentUpdateException skipped) {
            LOGGER.info("{}: reservation {} skipped, it changed meanwhile: {}", name, reservationId.value(),
                    skipped.getMessage());
        } catch (RuntimeException failure) {
            LOGGER.warn("{}: reservation {} failed, it will be retried on the next run", name,
                    reservationId.value(), failure);
        }
        return false;
    }
}
