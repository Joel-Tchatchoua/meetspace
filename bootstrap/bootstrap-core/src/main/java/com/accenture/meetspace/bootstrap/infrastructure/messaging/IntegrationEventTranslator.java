package com.accenture.meetspace.bootstrap.infrastructure.messaging;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;

public interface IntegrationEventTranslator<E extends DomainEvent> {

    Class<E> translates();

    IntegrationEvent translate(E event);
}
