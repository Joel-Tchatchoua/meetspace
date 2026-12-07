package com.accenture.meetspace.reservation.integration.outbox;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.BrokerUnavailableException;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessageSender;
import org.springframework.amqp.AmqpException;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class RecordingSender implements OutboxMessageSender {

    private final List<OutboxMessage> sent = Collections.synchronizedList(new ArrayList<>());
    private final Set<UUID> refusedEntities = ConcurrentHashMap.newKeySet();
    private volatile boolean brokerDown;
    private final Duration latency;

    RecordingSender() {
        this(Duration.ZERO);
    }

    RecordingSender(Duration latency) {
        this.latency = latency;
    }

    void refuseEventsOf(UUID entityId) {
        refusedEntities.add(entityId);
    }

    void acceptEventsOf(UUID entityId) {
        refusedEntities.remove(entityId);
    }

    void brokerGoesDown() {
        brokerDown = true;
    }

    void brokerComesBack() {
        brokerDown = false;
    }

    List<OutboxMessage> sent() {
        synchronized (sent) {
            return List.copyOf(sent);
        }
    }

    List<UUID> sentEventIds() {
        return sent().stream().map(OutboxMessage::eventId).toList();
    }

    @Override
    public void send(OutboxMessage message) {
        if (brokerDown) {
            throw new BrokerUnavailableException("Cannot reach the broker", new IOException("connection refused"));
        }
        if (refusedEntities.contains(message.entityId())) {
            throw new AmqpException("Broker refused event " + message.eventId() + ": message too large");
        }
        pause();
        sent.add(message);
    }

    private void pause() {
        if (latency.isZero()) {
            return;
        }
        try {
            Thread.sleep(latency);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
