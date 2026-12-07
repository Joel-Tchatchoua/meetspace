package com.accenture.meetspace.reservation.integration.outbox;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.JpaOutboxEventStore;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxConfiguration;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxDomainEventPublisher;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxPurger;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxRelay;
import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceContextPropagation;
import com.accenture.meetspace.bootstrap.test.integration.JpaIntegrationTest;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCreatedTranslator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static java.util.stream.Collectors.groupingBy;
import static org.assertj.core.api.Assertions.assertThat;

@JpaIntegrationTest
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
@Import({OutboxConfiguration.class, JpaOutboxEventStore.class, OutboxDomainEventPublisher.class,
        ReservationCreatedTranslator.class, TraceContextPropagation.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("OutboxRelay")
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-11-02T06:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final int MAX_ATTEMPTS = 3;

    @Autowired
    OutboxDomainEventPublisher publisher;

    @Autowired
    JpaOutboxEventStore store;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbc;

    private static OutboxProperties properties(int purgeBatchSize) {
        return new OutboxProperties("meetspace.events", Duration.ofSeconds(5),
                new OutboxProperties.Relay(true, Duration.ofSeconds(1), 100, MAX_ATTEMPTS),
                new OutboxProperties.Purge(Duration.ofDays(7), "0 0 3 * * *", purgeBatchSize));
    }

    private OutboxRelay relay(RecordingSender sender) {
        return new OutboxRelay(store, sender, transactionManager, properties(1000), CLOCK,
                TraceContextPropagation.disabled());
    }

    private UUID append(UUID reservationId, Instant occurredOn) {
        var event = new ReservationCreated(UUID.randomUUID(), occurredOn, reservationId, UUID.randomUUID(),
                UUID.randomUUID(), occurredOn.plus(Duration.ofDays(1)), occurredOn.plus(Duration.ofDays(1).plusHours(1)));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> publisher.publish(List.of(event)));
        return event.eventId();
    }

    private UUID append(UUID reservationId) {
        return append(reservationId, NOW.minusSeconds(60));
    }

    private Instant publishedAt(UUID eventId) {
        var publishedAt = jdbc.queryForObject("select published_at from outbox_events where event_id = ?",
                Timestamp.class, eventId.toString());
        return publishedAt == null ? null : publishedAt.toInstant();
    }

    private int attempts(UUID eventId) {
        return jdbc.queryForObject("select attempts from outbox_events where event_id = ?", Integer.class,
                eventId.toString());
    }

    private String lastError(UUID eventId) {
        return jdbc.queryForObject("select last_error from outbox_events where event_id = ?", String.class,
                eventId.toString());
    }

    @Nested
    @DisplayName("relays a pending event")
    class RelaysAPendingEvent {

        @Test
        @DisplayName("with its contract, then marks it published so that it is not sent again")
        void withItsContractThenMarksItPublished() {
            var sender = new RecordingSender();
            var reservationId = UUID.randomUUID();
            var eventId = append(reservationId);

            assertThat(relay(sender).relayBatch()).isEqualTo(1);
            assertThat(relay(sender).relayBatch()).isZero();

            assertThat(sender.sent()).singleElement().satisfies(message -> {
                assertThat(message.eventId()).isEqualTo(eventId);
                assertThat(message.eventType()).isEqualTo("reservation.created");
                assertThat(message.schemaVersion()).isEqualTo(1);
                assertThat(message.entityType()).isEqualTo("reservation");
                assertThat(message.entityId()).isEqualTo(reservationId);
                assertThat(message.sequence()).isPositive();
                assertThat(message.occurredOn()).isEqualTo(NOW.minusSeconds(60));
                assertThat(message.payload()).contains(reservationId.toString());
            });
            assertThat(publishedAt(eventId)).isEqualTo(NOW);
        }
    }

    @Nested
    @DisplayName("keeps the order of each entity")
    class KeepsTheOrderOfEachEntity {

        @Test
        @DisplayName("by relaying only the oldest pending event of an entity per batch")
        void byRelayingOnlyTheOldestPendingEventOfAnEntity() {
            var sender = new RecordingSender();
            var first = UUID.randomUUID();
            var other = UUID.randomUUID();
            var secondOfFirst = append(first, NOW.minusSeconds(10));
            var firstOfFirst = append(first, NOW.minusSeconds(20));
            var firstOfOther = append(other, NOW.minusSeconds(5));

            relay(sender).relayBatch();
            assertThat(sender.sentEventIds()).containsExactly(firstOfFirst, firstOfOther);

            relay(sender).relayBatch();
            assertThat(sender.sentEventIds()).containsExactly(firstOfFirst, firstOfOther, secondOfFirst);
        }

        @Test
        @DisplayName("by their sequence when two events of an entity occurred at the same instant")
        void byTheirSequenceForTheSameInstant() {
            var sender = new RecordingSender();
            var reservationId = UUID.randomUUID();
            var first = append(reservationId, NOW.minusSeconds(10));
            var second = append(reservationId, NOW.minusSeconds(10));

            relay(sender).relayBatch();
            relay(sender).relayBatch();

            assertThat(sender.sentEventIds()).containsExactly(first, second);
            assertThat(sender.sent().get(0).sequence()).isLessThan(sender.sent().get(1).sequence());
        }

        @Test
        @DisplayName("even with two relays running together, without sending any event twice")
        void evenWithTwoRelaysRunningTogether() throws Exception {
            var sender = new RecordingSender(Duration.ofMillis(5));
            var entities = IntStream.range(0, 15).mapToObj(index -> UUID.randomUUID()).toList();
            var expected = new ArrayList<UUID>();
            for (var step = 0; step < 4; step++) {
                for (var entity : entities) {
                    expected.add(append(entity, NOW.minusSeconds(100 - step)));
                }
            }
            var go = new CountDownLatch(1);

            try (var executor = Executors.newFixedThreadPool(2)) {
                var relays = new ArrayList<Future<?>>();
                for (var instance = 0; instance < 2; instance++) {
                    var relay = relay(sender);
                    relays.add(executor.submit(() -> {
                        go.await();
                        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                        while (sender.sent().size() < expected.size() && System.nanoTime() < deadline) {
                            relay.relayBatch();
                        }
                        return null;
                    }));
                }
                go.countDown();
                for (var future : relays) {
                    future.get(40, TimeUnit.SECONDS);
                }
            }

            assertThat(sender.sentEventIds()).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(expected);
            sender.sent().stream()
                    .collect(groupingBy(OutboxMessage::entityId))
                    .values()
                    .forEach(messages -> assertThat(messages)
                            .extracting(OutboxMessage::occurredOn)
                            .isSorted());
        }
    }

    @Nested
    @DisplayName("when the broker refuses an event")
    class WhenTheBrokerRefusesAnEvent {

        @Test
        @DisplayName("records the attempt and holds back only the entity of that event")
        void holdsBackOnlyTheEntityOfThatEvent() {
            var sender = new RecordingSender();
            var failing = UUID.randomUUID();
            var healthy = UUID.randomUUID();
            var firstOfFailing = append(failing, NOW.minusSeconds(20));
            var secondOfFailing = append(failing, NOW.minusSeconds(10));
            var ofHealthy = append(healthy);
            sender.refuseEventsOf(failing);

            relay(sender).relayBatch();
            relay(sender).relayBatch();

            assertThat(sender.sentEventIds()).containsExactly(ofHealthy);
            assertThat(attempts(firstOfFailing)).isEqualTo(2);
            assertThat(lastError(firstOfFailing)).contains("message too large");
            assertThat(attempts(secondOfFailing)).isZero();

            sender.acceptEventsOf(failing);
            relay(sender).relayBatch();
            relay(sender).relayBatch();

            assertThat(sender.sentEventIds()).containsExactly(ofHealthy, firstOfFailing, secondOfFailing);
            assertThat(lastError(firstOfFailing)).isNull();
        }

        @Test
        @DisplayName("parks the event after the last attempt and keeps its entity blocked")
        void parksTheEventAfterTheLastAttempt() {
            var sender = new RecordingSender();
            var failing = UUID.randomUUID();
            var parked = append(failing, NOW.minusSeconds(20));
            append(failing, NOW.minusSeconds(10));
            sender.refuseEventsOf(failing);
            for (var attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
                relay(sender).relayBatch();
            }

            sender.acceptEventsOf(failing);

            assertThat(relay(sender).relayBatch()).isZero();
            assertThat(sender.sent()).isEmpty();
            assertThat(attempts(parked)).isEqualTo(MAX_ATTEMPTS);
            assertThat(publishedAt(parked)).isNull();
        }
    }

    @Nested
    @DisplayName("when the broker is unavailable")
    class WhenTheBrokerIsUnavailable {

        @Test
        @DisplayName("pauses without counting attempts nor parking anything, then resumes in order")
        void pausesThenResumesInOrder() {
            var sender = new RecordingSender();
            var reservationId = UUID.randomUUID();
            var first = append(reservationId, NOW.minusSeconds(20));
            var second = append(reservationId, NOW.minusSeconds(10));
            var other = append(UUID.randomUUID(), NOW.minusSeconds(15));
            sender.brokerGoesDown();

            for (var tick = 0; tick < MAX_ATTEMPTS * 3; tick++) {
                assertThat(relay(sender).relayBatch()).isZero();
            }

            assertThat(List.of(first, second, other)).allSatisfy(eventId -> {
                assertThat(attempts(eventId)).isZero();
                assertThat(lastError(eventId)).isNull();
            });

            sender.brokerComesBack();
            relay(sender).relayBatch();
            relay(sender).relayBatch();

            assertThat(sender.sentEventIds()).containsExactly(first, other, second);
        }
    }

    @Nested
    @DisplayName("OutboxPurger")
    class Purge {

        @Test
        @DisplayName("deletes only the events published before the retention period, batch after batch")
        void deletesOnlyTheEventsPublishedBeforeTheRetention() {
            var oldest = append(UUID.randomUUID());
            var old = append(UUID.randomUUID());
            var recent = append(UUID.randomUUID());
            var pending = append(UUID.randomUUID());
            markPublished(oldest, NOW.minus(Duration.ofDays(9)));
            markPublished(old, NOW.minus(Duration.ofDays(8)));
            markPublished(recent, NOW.minus(Duration.ofDays(6)));

            var purged = new OutboxPurger(store, transactionManager, properties(1), CLOCK).purge();

            assertThat(purged).isEqualTo(2);
            assertThat(jdbc.queryForList("select event_id from outbox_events", String.class))
                    .containsExactlyInAnyOrder(recent.toString(), pending.toString());
        }

        private void markPublished(UUID eventId, Instant publishedAt) {
            jdbc.update("update outbox_events set published_at = ? where event_id = ?", Timestamp.from(publishedAt),
                    eventId.toString());
        }
    }
}
