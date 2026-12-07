package com.accenture.meetspace.bootstrap.infrastructure.messaging;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record IntegrationEvent(UUID eventId, String eventType, int schemaVersion, String entityType, UUID entityId,
                               Instant occurredOn, Object payload) {

    public IntegrationEvent {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(occurredOn, "occurredOn");
        Objects.requireNonNull(payload, "payload");
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be at least 1");
        }
    }
}
