package com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

@Component
public class Inbox {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public Inbox(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbc = jdbc;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public boolean consumeOnce(UUID eventId, String consumer, Runnable handling) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(consumer, "consumer");
        Objects.requireNonNull(handling, "handling");
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            if (!markProcessed(eventId, consumer)) {
                return false;
            }
            handling.run();
            return true;
        }));
    }

    private boolean markProcessed(UUID eventId, String consumer) {
        try {
            jdbc.update("insert into processed_events (event_id, consumer, processed_at) values (?, ?, ?)",
                    eventId.toString(), consumer, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
            return true;
        } catch (DuplicateKeyException alreadyProcessed) {
            return false;
        }
    }
}
