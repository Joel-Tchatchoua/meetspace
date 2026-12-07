package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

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

    public OutboxRelay(JpaOutboxEventStore store, OutboxMessageSender sender,
                       PlatformTransactionManager transactionManager, OutboxProperties properties, Clock clock) {
        this.store = store;
        this.sender = sender;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.settings = properties.relay();
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${meetspace.outbox.relay.poll-interval:1s}")
    public void relayPendingEvents() {
        relayBatch();
    }

    public int relayBatch() {
        var relayed = transactionTemplate.execute(status -> {
            var heads = store.lockPendingHeads(settings.maxAttempts(), settings.batchSize());
            heads.forEach(this::relay);
            return heads.size();
        });
        return relayed == null ? 0 : relayed;
    }

    private void relay(OutboxEventModel event) {
        try {
            sender.send(event.toMessage());
            event.markPublished(clock.instant());
        } catch (RuntimeException failure) {
            event.recordFailure(failure);
            if (event.isParked(settings.maxAttempts())) {
                LOGGER.error("Outbox event {} of {} {} parked after {} attempts, its entity is blocked: {}",
                        event.getEventId(), event.getEntityType(), event.getEntityId(), event.getAttempts(),
                        event.getLastError());
            } else {
                LOGGER.warn("Outbox event {} failed on attempt {}: {}", event.getEventId(), event.getAttempts(),
                        event.getLastError());
            }
        }
    }
}
