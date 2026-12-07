package com.accenture.meetspace.reservation.domain.events;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record ReservationTransferred(UUID eventId, Instant occurredOn, UUID reservationId, UUID roomId,
                                     Instant start, Instant end, UUID previousOrganizerId,
                                     UUID newOrganizerId) implements DomainEvent {
}
