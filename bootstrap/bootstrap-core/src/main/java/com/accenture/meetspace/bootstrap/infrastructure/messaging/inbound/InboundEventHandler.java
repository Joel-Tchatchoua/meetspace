package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import java.util.Objects;
import java.util.UUID;

public abstract class InboundEventHandler<P> {

    private final String eventType;
    private final int schemaVersion;
    private final Class<P> payloadType;

    protected InboundEventHandler(String eventType, int schemaVersion, Class<P> payloadType) {
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.payloadType = Objects.requireNonNull(payloadType, "payloadType");
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be at least 1");
        }
        this.schemaVersion = schemaVersion;
    }

    public final String eventType() {
        return eventType;
    }

    public final int schemaVersion() {
        return schemaVersion;
    }

    final Class<P> payloadType() {
        return payloadType;
    }

    protected void validate(P payload) {
    }

    protected abstract void handle(UUID eventId, P payload);

    protected final UnreadableEventException unreadable(String reason) {
        return new UnreadableEventException(eventType, reason);
    }
}
