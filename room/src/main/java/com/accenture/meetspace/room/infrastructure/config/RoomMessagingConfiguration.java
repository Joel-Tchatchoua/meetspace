package com.accenture.meetspace.room.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.EventSubscription;
import com.accenture.meetspace.room.infrastructure.adapters.in.messaging.ReservationChangeHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "meetspace.room.listeners.enabled", matchIfMissing = true)
public class RoomMessagingConfiguration {

    @Bean
    EventSubscription reservationEventsSubscription(CommandBus commandBus) {
        return new EventSubscription(ReservationChangeHandler.QUEUE, ReservationChangeHandler.all(commandBus));
    }
}
