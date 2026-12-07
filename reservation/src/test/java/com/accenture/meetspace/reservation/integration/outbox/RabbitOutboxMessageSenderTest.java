package com.accenture.meetspace.reservation.integration.outbox;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.BrokerUnavailableException;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit.RabbitOutboxMessageSender;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBroker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.CustomExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RabbitOutboxMessageSender")
class RabbitOutboxMessageSenderTest {

    private static final Instant OCCURRED_ON = Instant.parse("2026-11-02T06:00:00Z");
    private static final int PARTITIONS = 4;

    private final CachingConnectionFactory connectionFactory = RabbitTestBroker.connectionFactory();
    private final RabbitAdmin admin = new RabbitAdmin(connectionFactory);
    private final RabbitTemplate consumer = new RabbitTemplate(connectionFactory);
    private final String exchange = "meetspace.events.test." + UUID.randomUUID();
    private final List<String> queues = new ArrayList<>();
    private final List<String> exchanges = new ArrayList<>();

    @BeforeEach
    void declareTheEventsExchange() {
        exchanges.add(exchange);
        admin.declareExchange(new TopicExchange(exchange, false, true));
    }

    @AfterEach
    void deleteTheTopology() {
        queues.forEach(admin::deleteQueue);
        exchanges.forEach(admin::deleteExchange);
    }

    private RabbitOutboxMessageSender sender(String exchange) {
        return new RabbitOutboxMessageSender(connectionFactory, new OutboxProperties(exchange,
                Duration.ofSeconds(5), null, null));
    }

    private String queueBoundTo(String exchange, String routingKey) {
        var queue = admin.declareQueue(new Queue("outbox.test." + UUID.randomUUID(), false, false, false));
        queues.add(queue);
        admin.declareBinding(new Binding(queue, Binding.DestinationType.QUEUE, exchange, routingKey, null));
        return queue;
    }

    private static OutboxMessage message(UUID entityId, long sequence) {
        return new OutboxMessage(UUID.randomUUID(), "reservation.created", 1, "reservation", entityId, sequence,
                OCCURRED_ON, "{\"reservationId\":\"" + entityId + "\"}");
    }

    private List<Message> drain(String queue) {
        var messages = new ArrayList<Message>();
        Message received;
        while ((received = consumer.receive(queue, 500)) != null) {
            messages.add(received);
        }
        return messages;
    }

    @Test
    @DisplayName("publishes the payload with the event metadata once the broker confirms it")
    void publishesThePayloadWithTheEventMetadata() {
        var queue = queueBoundTo(exchange, "reservation.#");
        var message = message(UUID.randomUUID(), 42);

        sender(exchange).send(message);

        var received = consumer.receive(queue, 2000);
        assertThat(received).isNotNull();
        assertThat(new String(received.getBody(), StandardCharsets.UTF_8)).isEqualTo(message.payload());
        var properties = received.getMessageProperties();
        assertThat(properties.getReceivedRoutingKey()).isEqualTo("reservation.created");
        assertThat(properties.getMessageId()).isEqualTo(message.eventId().toString());
        assertThat(properties.getType()).isEqualTo("reservation.created");
        assertThat(properties.getContentType()).isEqualTo("application/json");
        assertThat(properties.getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(properties.getTimestamp().toInstant()).isEqualTo(OCCURRED_ON);
        assertThat(properties.<String>getHeader("entity_id")).isEqualTo(message.entityId().toString());
        assertThat(properties.<String>getHeader("entity_type")).isEqualTo("reservation");
        assertThat(properties.<Long>getHeader("sequence")).isEqualTo(42L);
        assertThat(properties.<Integer>getHeader("schema_version")).isEqualTo(1);
    }

    @Test
    @DisplayName("considers an event that no queue listens to yet as sent")
    void considersAnUnroutedEventAsSent() {
        sender(exchange).send(message(UUID.randomUUID(), 1));
    }

    @Test
    @DisplayName("fails when the broker refuses the message, so that the relay retries it")
    void failsWhenTheBrokerRefusesTheMessage() {
        var sender = sender("meetspace.events.missing." + UUID.randomUUID());

        assertThatThrownBy(() -> sender.send(message(UUID.randomUUID(), 1)))
                .isInstanceOf(AmqpException.class)
                .isNotInstanceOf(BrokerUnavailableException.class);
    }

    @Test
    @DisplayName("reports an unreachable broker, which says nothing about the event")
    void reportsAnUnreachableBroker() {
        var unreachable = new CachingConnectionFactory("localhost", 1);
        unreachable.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        unreachable.setPublisherReturns(true);
        var sender = new RabbitOutboxMessageSender(unreachable, new OutboxProperties(exchange, Duration.ofSeconds(5),
                null, null));

        assertThatThrownBy(() -> sender.send(message(UUID.randomUUID(), 1)))
                .isInstanceOf(BrokerUnavailableException.class);
        unreachable.destroy();
    }

    @Test
    @DisplayName("refuses a connection without publisher confirms")
    void refusesAConnectionWithoutPublisherConfirms() {
        var withoutConfirms = new CachingConnectionFactory("localhost");

        assertThatThrownBy(() -> new RabbitOutboxMessageSender(withoutConfirms, new OutboxProperties(
                exchange, Duration.ofSeconds(5), null, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("publisher-confirm-type=correlated");
        withoutConfirms.destroy();
    }

    @Test
    @DisplayName("lets a consistent hash exchange route every event of an entity to the same partition, in order")
    void letsAConsistentHashExchangeRouteAnEntityToOnePartition() {
        var partitions = new CustomExchange(exchange + ".partitions", "x-consistent-hash", false, true,
                Map.of("hash-header", "entity_id"));
        admin.declareExchange(partitions);
        exchanges.add(partitions.getName());
        admin.declareBinding(BindingBuilder.bind(partitions).to(new TopicExchange(exchange)).with("reservation.#"));
        var partitionQueues = IntStream.range(0, PARTITIONS)
                .mapToObj(partition -> queueBoundTo(partitions.getName(), "1"))
                .toList();
        var entities = IntStream.range(0, 12).mapToObj(index -> UUID.randomUUID()).toList();
        var sender = sender(exchange);
        for (var sequence = 1L; sequence <= 5; sequence++) {
            for (var entity : entities) {
                sender.send(message(entity, sequence));
            }
        }

        var partitionOf = new HashMap<String, String>();
        var sequencesOf = new HashMap<String, List<Long>>();
        for (var queue : partitionQueues) {
            for (var received : drain(queue)) {
                var entity = received.getMessageProperties().<String>getHeader("entity_id");
                assertThat(partitionOf.putIfAbsent(entity, queue)).isIn(null, queue);
                sequencesOf.computeIfAbsent(entity, key -> new ArrayList<>())
                        .add(received.getMessageProperties().<Long>getHeader("sequence"));
            }
        }

        assertThat(sequencesOf).hasSize(entities.size());
        assertThat(sequencesOf.values()).allSatisfy(sequences -> assertThat(sequences).containsExactly(1L, 2L, 3L,
                4L, 5L));
        assertThat(Set.copyOf(partitionOf.values())).as("partitions used").hasSizeGreaterThan(1);
    }
}
