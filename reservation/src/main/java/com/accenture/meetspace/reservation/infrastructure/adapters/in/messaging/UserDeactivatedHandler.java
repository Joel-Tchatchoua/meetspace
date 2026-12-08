package com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommand;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class UserDeactivatedHandler extends InboundEventHandler<UserDeactivatedHandler.UserDeactivated> {

    public static final String QUEUE = "reservation.user-deactivated";
    public static final String EVENT_TYPE = "user.deactivated";

    private static final Logger LOGGER = LoggerFactory.getLogger(UserDeactivatedHandler.class);

    private final CommandBus commandBus;

    public UserDeactivatedHandler(CommandBus commandBus) {
        super(EVENT_TYPE, 1, UserDeactivated.class);
        this.commandBus = commandBus;
    }

    @Override
    protected void validate(UserDeactivated event) {
        if (event.userId() == null || event.deactivatedBy() == null) {
            throw unreadable("its payload lacks userId or deactivatedBy");
        }
    }

    @Override
    protected void handle(InboundEvent<UserDeactivated> inbound) {
        var event = inbound.payload();
        var response = commandBus.dispatch(new CancelUpcomingReservationsCommand(event.userId(),
                event.deactivatedBy()));
        LOGGER.info("Cancelled {} upcoming reservation(s) of deactivated user {}",
                response.cancelledReservationIds().size(), event.userId());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserDeactivated(UUID userId, UUID deactivatedBy) {
    }
}
