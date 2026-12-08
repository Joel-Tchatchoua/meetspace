package com.accenture.meetspace.user.profile.domain.events;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record UserRegistered(UUID eventId, Instant occurredOn, UUID userId, String username)
        implements DomainEvent {
}
