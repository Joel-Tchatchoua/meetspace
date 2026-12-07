package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Component
@ConditionalOnBooleanProperty(name = "meetspace.outbox.relay.enabled", matchIfMissing = true)
public class OutboxPurger {

    private final JpaOutboxEventStore store;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties.Purge settings;
    private final Clock clock;

    public OutboxPurger(JpaOutboxEventStore store, PlatformTransactionManager transactionManager,
                        OutboxProperties properties, Clock clock) {
        this.store = store;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.settings = properties.purge();
        this.clock = clock;
    }

    @Scheduled(cron = "${meetspace.outbox.purge.cron:0 0 3 * * *}")
    public void purgePublishedEvents() {
        purge();
    }

    public int purge() {
        var threshold = clock.instant().minus(settings.retention());
        var total = 0;
        int deleted;
        do {
            deleted = transactionTemplate.execute(
                    status -> store.deletePublishedBefore(threshold, settings.batchSize()));
            total += deleted;
        } while (deleted == settings.batchSize());
        return total;
    }
}
