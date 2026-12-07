package com.accenture.meetspace.reservation.domain.events;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record ReservationCancelled(UUID eventId, Instant occurredOn, UUID reservationId, UUID roomId,
                                   Instant start, Instant end, UUID cancelledBy) implements DomainEvent {
}
