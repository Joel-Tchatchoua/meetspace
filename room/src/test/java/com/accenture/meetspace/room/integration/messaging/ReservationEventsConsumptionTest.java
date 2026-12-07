package com.accenture.meetspace.room.integration.messaging;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventListener;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit.RabbitOutboxMessageSender;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBroker;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.room.infrastructure.adapters.in.messaging.ReservationChangeHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@E2ETest
@Import(RabbitTestBrokerConfiguration.class)
@TestPropertySource(properties = {
        "meetspace.room.listeners.enabled=true",
        "meetspace.messaging.consumers.retry-delay=20ms",
        "meetspace.messaging.consumers.max-retry-delay=50ms"
})
@DisplayName("Consuming the reservation events, on MySQL and RabbitMQ")
class ReservationEventsConsumptionTest {

    private static final Instant NINE = Instant.parse("2026-11-03T05:00:00Z");
    private static final Instant TEN = NINE.plus(Duration.ofHours(1));
    private static final Instant ELEVEN = TEN.plus(Duration.ofHours(1));
    private static final String DEAD_LETTER_QUEUE = ReservationChangeHandler.QUEUE + ".dlq";
    private static final Duration PATIENCE = Duration.ofSeconds(10);

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    OutboxProperties outboxProperties;

    @Autowired
    List<Declarables> topologies;

    private final RabbitAdmin admin = new RabbitAdmin(RabbitTestBroker.connectionFactory());
    private final RabbitTemplate broker = new RabbitTemplate(RabbitTestBroker.connectionFactory());
    private final UUID reservationId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void emptyTheQueues() {
        admin.purgeQueue(ReservationChangeHandler.QUEUE, false);
        admin.purgeQueue(DEAD_LETTER_QUEUE, false);
    }

    private UUID publish(String type, long sequence, Instant start, Instant end) {
        var eventId = UUID.randomUUID();
        publish(eventId, type, sequence, start, end);
        return eventId;
    }

    private void publish(UUID eventId, String type, long sequence, Instant start, Instant end) {
        new RabbitOutboxMessageSender(RabbitTestBroker.connectionFactory(), outboxProperties)
                .send(new OutboxMessage(eventId, type, 1, "reservation", reservationId, sequence, start,
                        "{\"reservationId\":\"" + reservationId + "\",\"organizerId\":\"" + UUID.randomUUID()
                                + "\",\"roomId\":\"" + roomId + "\",\"start\":\"" + start + "\",\"end\":\"" + end
                                + "\"}"));
    }

    private void awaitProcessed(UUID eventId) {
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(jdbc.queryForObject(
                "select count(*) from processed_events where event_id = ? and consumer = ?", Integer.class,
                eventId.toString(), ReservationChangeHandler.QUEUE)).isOne());
    }

    private Map<String, Object> booking() {
        return jdbc.queryForMap("select room_id, start_at, end_at, active, last_sequence from room_bookings "
                + "where id = ?", reservationId.toString());
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    @Test
    @DisplayName("binds its single queue to every reservation event, dead-lettering to its own DLQ")
    void bindsItsSingleQueueToEveryReservationEvent() {
        var bindings = topologies.stream()
                .flatMap(declarables -> declarables.getDeclarables().stream())
                .filter(Binding.class::isInstance).map(Binding.class::cast)
                .filter(binding -> binding.getDestination().equals(ReservationChangeHandler.QUEUE))
                .map(Binding::getRoutingKey)
                .toList();

        assertThat(bindings).containsExactlyInAnyOrder("reservation.created", "reservation.rescheduled",
                "reservation.transferred", "reservation.cancelled", "reservation.released", "reservation.completed");
    }

    @Test
    @DisplayName("a created event makes the room busy, a cancelled event frees it")
    void createdMakesBusyCancelledFrees() {
        awaitProcessed(publish("reservation.created", 1, NINE, TEN));

        assertThat(booking())
                .containsEntry("room_id", roomId.toString())
                .containsEntry("start_at", utc(NINE))
                .containsEntry("end_at", utc(TEN))
                .containsEntry("active", true);

        awaitProcessed(publish("reservation.cancelled", 2, NINE, TEN));

        assertThat(booking()).containsEntry("active", false).containsEntry("last_sequence", 2L);
    }

    @Test
    @DisplayName("processes a duplicate event only once")
    void processesADuplicateOnlyOnce() {
        var eventId = publish("reservation.created", 1, NINE, TEN);
        awaitProcessed(eventId);

        publish(eventId, "reservation.created", 7, TEN, ELEVEN);
        awaitProcessed(publish("reservation.transferred", 2, NINE, TEN));

        assertThat(booking()).containsEntry("start_at", utc(NINE)).containsEntry("last_sequence", 2L);
    }

    @Test
    @DisplayName("ignores an older event that arrives late")
    void ignoresAnOlderEventArrivingLate() {
        awaitProcessed(publish("reservation.created", 1, NINE, TEN));
        awaitProcessed(publish("reservation.cancelled", 3, NINE, TEN));

        awaitProcessed(publish("reservation.rescheduled", 2, TEN, ELEVEN));

        assertThat(booking())
                .containsEntry("start_at", utc(NINE))
                .containsEntry("active", false)
                .containsEntry("last_sequence", 3L);
    }

    @Test
    @DisplayName("keeps the order of the events of a reservation, whatever their type")
    void keepsTheOrderOfTheEvents() {
        publish("reservation.created", 1, NINE, TEN);
        publish("reservation.rescheduled", 2, TEN, ELEVEN);
        var last = publish("reservation.completed", 3, TEN, ELEVEN);

        awaitProcessed(last);

        assertThat(booking())
                .containsEntry("start_at", utc(TEN))
                .containsEntry("active", false)
                .containsEntry("last_sequence", 3L);
    }

    @Test
    @DisplayName("dead-letters at once an event without a slot, without blocking the queue")
    void deadLettersAnEventWithoutASlot() {
        var poison = MessageBuilder.withBody(("{\"reservationId\":\"" + reservationId + "\"}")
                        .getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .build();
        broker.send(outboxProperties.exchange(), "reservation.created", poison);

        var deadLetter = broker.receive(DEAD_LETTER_QUEUE, PATIENCE.toMillis());

        assertThat(deadLetter).isNotNull();
        assertThat(deadLetter.getBody()).isEqualTo(poison.getBody());
        awaitProcessed(publish("reservation.created", 2, NINE, TEN));
        assertThat(booking()).containsEntry("active", true);
    }
}
