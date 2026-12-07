package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEventTranslator;
import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceContextPropagation;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class OutboxDomainEventPublisher implements DomainEventPublisher {

    private final Map<Class<?>, IntegrationEventTranslator<?>> translators;
    private final JpaOutboxEventStore store;
    private final JsonMapper jsonMapper;
    private final TraceContextPropagation propagation;

    public OutboxDomainEventPublisher(List<IntegrationEventTranslator<?>> translators, JpaOutboxEventStore store,
                                      JsonMapper jsonMapper, TraceContextPropagation propagation) {
        this.translators = translators.stream()
                .collect(Collectors.toUnmodifiableMap(IntegrationEventTranslator::translates, Function.identity(),
                        (first, second) -> {
                            throw new IllegalStateException(
                                    "Several translators registered for " + first.translates().getName());
                        }));
        this.store = store;
        this.jsonMapper = jsonMapper;
        this.propagation = propagation;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(List<DomainEvent> events) {
        events.stream()
                .map(this::translate)
                .map(this::toOutboxEvent)
                .forEach(store::append);
    }

    @SuppressWarnings("unchecked")
    private <E extends DomainEvent> IntegrationEvent translate(E event) {
        var translator = (IntegrationEventTranslator<E>) translators.get(event.getClass());
        if (translator == null) {
            throw new IllegalStateException("No integration translator registered for " + event.getClass().getName());
        }
        return translator.translate(event);
    }

    private OutboxEventModel toOutboxEvent(IntegrationEvent event) {
        return new OutboxEventModel(event.eventId(), event.entityType(), event.entityId(), event.eventType(),
                event.schemaVersion(), jsonMapper.writeValueAsString(event.payload()), propagation.current(),
                event.occurredOn());
    }
}
