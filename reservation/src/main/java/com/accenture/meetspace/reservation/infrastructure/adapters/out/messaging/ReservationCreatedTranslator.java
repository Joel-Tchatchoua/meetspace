package com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEventTranslator;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class ReservationCreatedTranslator implements IntegrationEventTranslator<ReservationCreated> {

    public static final String EVENT_TYPE = "reservation.created";
    public static final int SCHEMA_VERSION = 1;
    public static final String ENTITY_TYPE = "reservation";

    @Override
    public Class<ReservationCreated> translates() {
        return ReservationCreated.class;
    }

    @Override
    public IntegrationEvent translate(ReservationCreated event) {
        return new IntegrationEvent(event.eventId(), EVENT_TYPE, SCHEMA_VERSION, ENTITY_TYPE,
                event.reservationId(), event.occurredOn(), new Payload(event.reservationId(), event.organizerId(),
                event.roomId(), event.start(), event.end()));
    }

    public record Payload(UUID reservationId, UUID organizerId, UUID roomId, Instant start, Instant end) {
    }
}
