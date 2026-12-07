package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

public final class InboundEventListener implements MessageListener {

    public static final String SCHEMA_VERSION = "schema_version";

    private static final Logger LOGGER = LoggerFactory.getLogger(InboundEventListener.class);

    private final EventSubscription subscription;
    private final Inbox inbox;
    private final JsonMapper jsonMapper;

    public InboundEventListener(EventSubscription subscription, Inbox inbox, JsonMapper jsonMapper) {
        this.subscription = subscription;
        this.inbox = inbox;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void onMessage(Message message) {
        consume(subscription.handler(), message);
    }

    private <P> void consume(InboundEventHandler<P> handler, Message message) {
        ensureRoutedAs(handler, message);
        var eventId = eventIdOf(handler, message);
        ensureSupportedVersion(handler, message);
        var payload = payloadOf(handler, message);
        handler.validate(payload);
        var handled = inbox.consumeOnce(eventId, subscription.queue(), () -> handler.handle(eventId, payload));
        if (!handled) {
            LOGGER.info("Skipped event {} {} on {}: already processed", handler.eventType(), eventId,
                    subscription.queue());
        }
    }

    private static void ensureRoutedAs(InboundEventHandler<?> handler, Message message) {
        var routingKey = message.getMessageProperties().getReceivedRoutingKey();
        if (!handler.eventType().equals(routingKey)) {
            throw handler.unreadable("it was routed as " + routingKey);
        }
    }

    private static UUID eventIdOf(InboundEventHandler<?> handler, Message message) {
        var messageId = message.getMessageProperties().getMessageId();
        if (messageId == null) {
            throw handler.unreadable("it has no message id");
        }
        try {
            return UUID.fromString(messageId);
        } catch (IllegalArgumentException notAUuid) {
            throw handler.unreadable("its message id " + messageId + " is not a UUID");
        }
    }

    private static void ensureSupportedVersion(InboundEventHandler<?> handler, Message message) {
        Object version = message.getMessageProperties().getHeader(SCHEMA_VERSION);
        if (!(version instanceof Number number) || number.intValue() != handler.schemaVersion()) {
            throw handler.unreadable("schema version " + version + " is not supported");
        }
    }

    private <P> P payloadOf(InboundEventHandler<P> handler, Message message) {
        P payload;
        try {
            payload = jsonMapper.readValue(message.getBody(), handler.payloadType());
        } catch (JacksonException malformed) {
            throw handler.unreadable("its payload is not valid JSON: " + malformed.getOriginalMessage());
        }
        if (payload == null) {
            throw handler.unreadable("its payload is empty");
        }
        return payload;
    }
}
