package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import java.util.Objects;
import java.util.UUID;

public record InboundEvent<P>(UUID eventId, long sequence, P payload) {

    public InboundEvent {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(payload, "payload");
    }
}
