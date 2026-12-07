package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public record EventSubscription(String queue, List<InboundEventHandler<?>> handlers) {

    public EventSubscription {
        Objects.requireNonNull(queue, "queue");
        Objects.requireNonNull(handlers, "handlers");
        if (queue.isBlank()) {
            throw new IllegalArgumentException("queue must not be blank");
        }
        if (handlers.isEmpty()) {
            throw new IllegalArgumentException("A subscription needs at least one handler");
        }
        var types = handlers.stream().map(InboundEventHandler::eventType).collect(Collectors.toSet());
        if (types.size() != handlers.size()) {
            throw new IllegalArgumentException("Several handlers of " + queue + " handle the same event type");
        }
        handlers = List.copyOf(handlers);
    }

    public EventSubscription(String queue, InboundEventHandler<?>... handlers) {
        this(queue, List.of(handlers));
    }

    public String deadLetterQueue() {
        return queue + ".dlq";
    }

    public Optional<InboundEventHandler<?>> handlerFor(String eventType) {
        return handlers.stream().filter(handler -> handler.eventType().equals(eventType)).findFirst();
    }
}
