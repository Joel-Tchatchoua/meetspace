package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OutboxMessage(UUID eventId, String eventType, int schemaVersion, String entityType, UUID entityId,
                            long sequence, Instant occurredOn, String payload, Map<String, String> traceContext) {

    public OutboxMessage {
        traceContext = Map.copyOf(traceContext);
    }

    public OutboxMessage(UUID eventId, String eventType, int schemaVersion, String entityType, UUID entityId,
                         long sequence, Instant occurredOn, String payload) {
        this(eventId, eventType, schemaVersion, entityType, entityId, sequence, occurredOn, payload, Map.of());
    }
}
