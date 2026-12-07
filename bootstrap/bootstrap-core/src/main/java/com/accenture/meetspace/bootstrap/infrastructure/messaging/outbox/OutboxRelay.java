package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceContextPropagation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Component
@ConditionalOnBooleanProperty(name = "meetspace.outbox.relay.enabled", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxRelay.class);

    private final JpaOutboxEventStore store;
    private final OutboxMessageSender sender;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties.Relay settings;
    private final Clock clock;
    private final TraceContextPropagation propagation;

    public OutboxRelay(JpaOutboxEventStore store, OutboxMessageSender sender,
                       PlatformTransactionManager transactionManager, OutboxProperties properties, Clock clock,
                       TraceContextPropagation propagation) {
        this.store = store;
        this.sender = sender;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.settings = properties.relay();
        this.clock = clock;
        this.propagation = propagation;
    }

    @Scheduled(fixedDelayString = "${meetspace.outbox.relay.poll-interval:1s}")
    public void relayPendingEvents() {
        relayBatch();
    }

    public int relayBatch() {
        var relayed = transactionTemplate.execute(status -> {
            var published = 0;
            for (var event : store.lockPendingHeads(settings.maxAttempts(), settings.batchSize())) {
                try {
                    send(event.toMessage());
                    event.markPublished(clock.instant());
                    published++;
                } catch (BrokerUnavailableException unavailable) {
                    LOGGER.warn("Outbox relay paused, the broker is unavailable: {}", unavailable.getMessage());
                    break;
                } catch (RuntimeException refusal) {
                    recordRefusal(event, refusal);
                }
            }
            return published;
        });
        return relayed == null ? 0 : relayed;
    }

    private void send(OutboxMessage message) {
        propagation.continueTrace(message.traceContext(), "outbox relay " + message.eventType(), () -> {
            sender.send(message);
            return message.eventId();
        });
    }

    private void recordRefusal(OutboxEventModel event, RuntimeException refusal) {
        event.recordRefusal(refusal);
        if (event.isParked(settings.maxAttempts())) {
            LOGGER.error("Outbox event {} of {} {} parked after {} attempts, its entity is blocked: {}",
                    event.getEventId(), event.getEntityType(), event.getEntityId(), event.getAttempts(),
                    event.getLastError());
        } else {
            LOGGER.warn("Outbox event {} refused on attempt {}: {}", event.getEventId(), event.getAttempts(),
                    event.getLastError());
        }
    }
}
