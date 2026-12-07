package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import java.time.Instant;
import java.util.UUID;

public record OutboxMessage(UUID eventId, String eventType, int schemaVersion, String entityType, UUID entityId,
                            long sequence, Instant occurredOn, String payload) {
}
