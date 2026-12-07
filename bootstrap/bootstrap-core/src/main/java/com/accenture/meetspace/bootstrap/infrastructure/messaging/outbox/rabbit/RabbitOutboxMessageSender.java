package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.BrokerUnavailableException;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessageSender;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class RabbitOutboxMessageSender implements OutboxMessageSender {

    public static final String ENTITY_ID = "entity_id";
    public static final String ENTITY_TYPE = "entity_type";
    public static final String SEQUENCE = "sequence";
    public static final String SCHEMA_VERSION = "schema_version";

    private static final Logger LOGGER = LoggerFactory.getLogger(RabbitOutboxMessageSender.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final Duration confirmTimeout;

    public RabbitOutboxMessageSender(ConnectionFactory connectionFactory, OutboxProperties properties) {
        this(connectionFactory, properties, null);
    }

    public RabbitOutboxMessageSender(ConnectionFactory connectionFactory, OutboxProperties properties,
                                     ApplicationContext observedBy) {
        if (!connectionFactory.isPublisherConfirms() || !connectionFactory.isPublisherReturns()) {
            throw new IllegalStateException("The outbox needs spring.rabbitmq.publisher-confirm-type=correlated "
                    + "and spring.rabbitmq.publisher-returns=true to know what the broker did with each event");
        }
        this.rabbitTemplate = new RabbitTemplate(connectionFactory);
        this.rabbitTemplate.setMandatory(true);
        if (observedBy != null) {
            this.rabbitTemplate.setApplicationContext(observedBy);
            this.rabbitTemplate.setObservationEnabled(true);
        }
        this.exchange = properties.exchange();
        this.confirmTimeout = properties.confirmTimeout();
    }

    @Override
    public void send(OutboxMessage message) {
        var correlation = new CorrelationData(message.eventId().toString());
        try {
            rabbitTemplate.send(exchange, message.eventType(), toAmqp(message), correlation);
        } catch (AmqpConnectException unreachable) {
            throw new BrokerUnavailableException("Cannot reach the broker", unreachable);
        }
        var confirm = awaitConfirm(correlation);
        if (!confirm.ack()) {
            throw new AmqpException("Broker refused event " + message.eventId() + ": " + confirm.reason());
        }
        if (correlation.getReturned() != null) {
            LOGGER.warn("Event {} {} routed to no queue on {}: no consumer is bound yet", message.eventType(),
                    message.eventId(), exchange);
        }
    }

    private CorrelationData.Confirm awaitConfirm(CorrelationData correlation) {
        try {
            return correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new BrokerUnavailableException("No broker confirm within " + confirmTimeout, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BrokerUnavailableException("Interrupted while waiting for the broker confirm", e);
        } catch (ExecutionException e) {
            throw new AmqpException("Broker confirm failed", e.getCause());
        }
    }

    private static Message toAmqp(OutboxMessage message) {
        return MessageBuilder.withBody(message.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(message.eventId().toString())
                .setType(message.eventType())
                .setTimestamp(Date.from(message.occurredOn()))
                .setHeader(ENTITY_ID, message.entityId().toString())
                .setHeader(ENTITY_TYPE, message.entityType())
                .setHeader(SEQUENCE, message.sequence())
                .setHeader(SCHEMA_VERSION, message.schemaVersion())
                .build();
    }
}
