package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

public class UnreadableEventException extends AmqpRejectAndDontRequeueException {

    public UnreadableEventException(String eventType, String reason) {
        super("Cannot read " + eventType + ": " + reason);
    }
}
