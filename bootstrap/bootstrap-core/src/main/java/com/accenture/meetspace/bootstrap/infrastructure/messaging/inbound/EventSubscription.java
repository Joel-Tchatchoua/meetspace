package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import java.util.Objects;

public record EventSubscription(String queue, InboundEventHandler<?> handler) {

    public EventSubscription {
        Objects.requireNonNull(queue, "queue");
        Objects.requireNonNull(handler, "handler");
        if (queue.isBlank()) {
            throw new IllegalArgumentException("queue must not be blank");
        }
    }

    public String deadLetterQueue() {
        return queue + ".dlq";
    }
}
