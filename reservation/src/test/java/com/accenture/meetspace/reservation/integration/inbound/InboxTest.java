package com.accenture.meetspace.reservation.integration.inbound;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.Inbox;
import com.accenture.meetspace.bootstrap.test.integration.JpaIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JpaIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Inbox")
class InboxTest {

    private static final String CONSUMER = "reservation.user-deactivated";

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T06:00:00Z"), ZoneOffset.UTC);

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    private Inbox inbox;

    @BeforeEach
    void setUp() {
        inbox = new Inbox(jdbc, transactionManager, CLOCK);
    }

    @Test
    @DisplayName("handles an event once per consumer, whatever the number of deliveries")
    void handlesAnEventOncePerConsumer() {
        var eventId = UUID.randomUUID();
        var handled = new AtomicInteger();

        var first = inbox.consumeOnce(eventId, CONSUMER, handled::incrementAndGet);
        var redelivery = inbox.consumeOnce(eventId, CONSUMER, handled::incrementAndGet);

        assertThat(first).isTrue();
        assertThat(redelivery).isFalse();
        assertThat(handled).hasValue(1);
    }

    @Test
    @DisplayName("lets another consumer handle the same event")
    void letsAnotherConsumerHandleTheSameEvent() {
        var eventId = UUID.randomUUID();
        var handled = new AtomicInteger();

        inbox.consumeOnce(eventId, CONSUMER, handled::incrementAndGet);
        inbox.consumeOnce(eventId, "notification.user-deactivated", handled::incrementAndGet);

        assertThat(handled).hasValue(2);
    }

    @Test
    @DisplayName("forgets a failed handling, so that the redelivery handles it again")
    void forgetsAFailedHandling() {
        var eventId = UUID.randomUUID();

        assertThatThrownBy(() -> inbox.consumeOnce(eventId, CONSUMER, () -> {
            throw new IllegalStateException("database hiccup");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject("select count(*) from processed_events where event_id = ?", Integer.class,
                eventId.toString())).isZero();
        assertThat(inbox.consumeOnce(eventId, CONSUMER, () -> { })).isTrue();
    }

    @Test
    @DisplayName("records when the event was processed")
    void recordsWhenTheEventWasProcessed() {
        var eventId = UUID.randomUUID();

        inbox.consumeOnce(eventId, CONSUMER, () -> { });

        assertThat(jdbc.queryForObject("select processed_at from processed_events where event_id = ?", String.class,
                eventId.toString())).startsWith("2026-11-02 06:00:00");
    }
}
