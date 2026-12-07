package com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEventTranslator;
import com.accenture.meetspace.reservation.domain.events.ReservationCompleted;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class ReservationCompletedTranslator implements IntegrationEventTranslator<ReservationCompleted> {

    public static final String EVENT_TYPE = "reservation.completed";
    public static final int SCHEMA_VERSION = 1;

    @Override
    public Class<ReservationCompleted> translates() {
        return ReservationCompleted.class;
    }

    @Override
    public IntegrationEvent translate(ReservationCompleted event) {
        return new IntegrationEvent(event.eventId(), EVENT_TYPE, SCHEMA_VERSION,
                ReservationCreatedTranslator.ENTITY_TYPE, event.reservationId(), event.occurredOn(),
                new Payload(event.reservationId(), event.roomId(), event.start(), event.end()));
    }

    public record Payload(UUID reservationId, UUID roomId, Instant start, Instant end) {
    }
}
