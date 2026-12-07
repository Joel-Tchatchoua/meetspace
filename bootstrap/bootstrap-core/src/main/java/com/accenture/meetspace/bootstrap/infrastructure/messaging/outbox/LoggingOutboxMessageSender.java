package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "meetspace.outbox.sender", havingValue = "log")
public class LoggingOutboxMessageSender implements OutboxMessageSender {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoggingOutboxMessageSender.class);

    @Override
    public void send(OutboxMessage message) {
        LOGGER.info("Outbox event {} {} for {} {} (sequence {}): {}", message.eventType(), message.eventId(),
                message.entityType(), message.entityId(), message.sequence(), message.payload());
    }
}
