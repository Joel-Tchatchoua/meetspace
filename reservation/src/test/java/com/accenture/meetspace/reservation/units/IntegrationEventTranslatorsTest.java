package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.IntegrationEvent;
import com.accenture.meetspace.reservation.domain.events.ReservationCancelled;
import com.accenture.meetspace.reservation.domain.events.ReservationCompleted;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.domain.events.ReservationReleased;
import com.accenture.meetspace.reservation.domain.events.ReservationRescheduled;
import com.accenture.meetspace.reservation.domain.events.ReservationTransferred;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCancelledTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCompletedTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCreatedTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationReleasedTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationRescheduledTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationTransferredTranslator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Integration event translators")
class IntegrationEventTranslatorsTest {

    private static final UUID EVENT_ID = UUID.randomUUID();
    private static final Instant OCCURRED_ON = Instant.parse("2026-11-02T06:00:00Z");
    private static final UUID RESERVATION_ID = UUID.randomUUID();
    private static final UUID ROOM_ID = UUID.randomUUID();
    private static final Instant START = Instant.parse("2026-11-03T05:00:00Z");
    private static final Instant END = Instant.parse("2026-11-03T06:00:00Z");

    private static void assertEnvelope(IntegrationEvent event, String eventType) {
        assertThat(event.eventId()).isEqualTo(EVENT_ID);
        assertThat(event.eventType()).isEqualTo(eventType);
        assertThat(event.schemaVersion()).isEqualTo(1);
        assertThat(event.entityType()).isEqualTo("reservation");
        assertThat(event.entityId()).isEqualTo(RESERVATION_ID);
        assertThat(event.occurredOn()).isEqualTo(OCCURRED_ON);
    }

    @Test
    @DisplayName("translate a created reservation into reservation.created v1")
    void translateACreatedReservation() {
        var organizerId = UUID.randomUUID();
        var translator = new ReservationCreatedTranslator();

        var event = translator.translate(new ReservationCreated(EVENT_ID, OCCURRED_ON, RESERVATION_ID, organizerId,
                ROOM_ID, START, END));

        assertThat(translator.translates()).isEqualTo(ReservationCreated.class);
        assertEnvelope(event, "reservation.created");
        assertThat(event.payload()).isEqualTo(new ReservationCreatedTranslator.Payload(RESERVATION_ID, organizerId,
                ROOM_ID, START, END));
    }

    @Test
    @DisplayName("translate a rescheduled reservation into reservation.rescheduled v1")
    void translateARescheduledReservation() {
        var translator = new ReservationRescheduledTranslator();

        var event = translator.translate(new ReservationRescheduled(EVENT_ID, OCCURRED_ON, RESERVATION_ID, ROOM_ID,
                START, END));

        assertThat(translator.translates()).isEqualTo(ReservationRescheduled.class);
        assertEnvelope(event, "reservation.rescheduled");
        assertThat(event.payload()).isEqualTo(new ReservationRescheduledTranslator.Payload(RESERVATION_ID, ROOM_ID,
                START, END));
    }

    @Test
    @DisplayName("translate a cancelled reservation into reservation.cancelled v1")
    void translateACancelledReservation() {
        var cancelledBy = UUID.randomUUID();
        var translator = new ReservationCancelledTranslator();

        var event = translator.translate(new ReservationCancelled(EVENT_ID, OCCURRED_ON, RESERVATION_ID, ROOM_ID,
                START, END, cancelledBy));

        assertThat(translator.translates()).isEqualTo(ReservationCancelled.class);
        assertEnvelope(event, "reservation.cancelled");
        assertThat(event.payload()).isEqualTo(new ReservationCancelledTranslator.Payload(RESERVATION_ID, ROOM_ID,
                START, END, cancelledBy));
    }

    @Test
    @DisplayName("translate a transferred reservation into reservation.transferred v1")
    void translateATransferredReservation() {
        var previous = UUID.randomUUID();
        var next = UUID.randomUUID();
        var translator = new ReservationTransferredTranslator();

        var event = translator.translate(new ReservationTransferred(EVENT_ID, OCCURRED_ON, RESERVATION_ID, ROOM_ID,
                START, END, previous, next));

        assertThat(translator.translates()).isEqualTo(ReservationTransferred.class);
        assertEnvelope(event, "reservation.transferred");
        assertThat(event.payload()).isEqualTo(new ReservationTransferredTranslator.Payload(RESERVATION_ID, ROOM_ID,
                START, END, previous, next));
    }

    @Test
    @DisplayName("translate a released reservation into reservation.released v1")
    void translateAReleasedReservation() {
        var translator = new ReservationReleasedTranslator();

        var event = translator.translate(new ReservationReleased(EVENT_ID, OCCURRED_ON, RESERVATION_ID, ROOM_ID,
                START, END));

        assertThat(translator.translates()).isEqualTo(ReservationReleased.class);
        assertEnvelope(event, "reservation.released");
        assertThat(event.payload()).isEqualTo(new ReservationReleasedTranslator.Payload(RESERVATION_ID, ROOM_ID,
                START, END));
    }

    @Test
    @DisplayName("translate a completed reservation into reservation.completed v1")
    void translateACompletedReservation() {
        var translator = new ReservationCompletedTranslator();

        var event = translator.translate(new ReservationCompleted(EVENT_ID, OCCURRED_ON, RESERVATION_ID, ROOM_ID,
                START, END));

        assertThat(translator.translates()).isEqualTo(ReservationCompleted.class);
        assertEnvelope(event, "reservation.completed");
        assertThat(event.payload()).isEqualTo(new ReservationCompletedTranslator.Payload(RESERVATION_ID, ROOM_ID,
                START, END));
    }
}
