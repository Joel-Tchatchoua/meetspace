package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCreatedTranslator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReservationCreatedTranslator")
class ReservationCreatedTranslatorTest {

    private final ReservationCreatedTranslator translator = new ReservationCreatedTranslator();

    @Test
    @DisplayName("translates the domain event into version 1 of the reservation.created contract")
    void translatesIntoTheContract() {
        var event = new ReservationCreated(UUID.randomUUID(), Instant.parse("2026-11-02T06:00:00Z"),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Instant.parse("2026-11-03T05:00:00Z"),
                Instant.parse("2026-11-03T06:00:00Z"));

        var integrationEvent = translator.translate(event);

        assertThat(translator.translates()).isEqualTo(ReservationCreated.class);
        assertThat(integrationEvent.eventId()).isEqualTo(event.eventId());
        assertThat(integrationEvent.eventType()).isEqualTo("reservation.created");
        assertThat(integrationEvent.schemaVersion()).isEqualTo(1);
        assertThat(integrationEvent.entityType()).isEqualTo("reservation");
        assertThat(integrationEvent.entityId()).isEqualTo(event.reservationId());
        assertThat(integrationEvent.occurredOn()).isEqualTo(event.occurredOn());
        assertThat(integrationEvent.payload()).isEqualTo(new ReservationCreatedTranslator.Payload(
                event.reservationId(), event.organizerId(), event.roomId(), event.start(), event.end()));
    }
}
