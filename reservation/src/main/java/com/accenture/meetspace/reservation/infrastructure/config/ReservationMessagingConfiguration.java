package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.EventSubscription;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging.UserDeactivatedHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "meetspace.reservation.listeners.enabled", matchIfMissing = true)
public class ReservationMessagingConfiguration {

    @Bean
    EventSubscription userDeactivatedSubscription(CommandBus commandBus) {
        return new EventSubscription(UserDeactivatedHandler.QUEUE, new UserDeactivatedHandler(commandBus));
    }
}
