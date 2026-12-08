package com.accenture.meetspace.user.profile.infrastructure.adapters.out.messaging;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEventTranslator;
import com.accenture.meetspace.user.profile.domain.events.UserRegistered;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UserRegisteredTranslator implements IntegrationEventTranslator<UserRegistered> {

    public static final String EVENT_TYPE = "user.registered";
    public static final String ENTITY_TYPE = "user";
    public static final int SCHEMA_VERSION = 1;

    @Override
    public Class<UserRegistered> translates() {
        return UserRegistered.class;
    }

    @Override
    public IntegrationEvent translate(UserRegistered event) {
        return new IntegrationEvent(event.eventId(), EVENT_TYPE, SCHEMA_VERSION, ENTITY_TYPE, event.userId(),
                event.occurredOn(), new Payload(event.userId(), event.username()));
    }

    public record Payload(UUID userId, String username) {
    }
}
