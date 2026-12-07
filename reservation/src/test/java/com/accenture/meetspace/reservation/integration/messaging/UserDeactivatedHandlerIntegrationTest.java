package com.accenture.meetspace.reservation.integration.messaging;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.bus.CommandHandlerBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventListener;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxMessage;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxProperties;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.rabbit.RabbitOutboxMessageSender;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBroker;
import com.accenture.meetspace.bootstrap.test.messaging.RabbitTestBrokerConfiguration;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging.UserDeactivatedHandler;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

@E2ETest
@Import({RabbitTestBrokerConfiguration.class, UserDeactivatedHandlerIntegrationTest.Controlled.class})
@TestPropertySource(properties = {
        "meetspace.reservation.listeners.enabled=true",
        "meetspace.messaging.consumers.retry-delay=20ms",
        "meetspace.messaging.consumers.max-retry-delay=50ms"
})
@DisplayName("Consuming user.deactivated, on MySQL and RabbitMQ")
class UserDeactivatedHandlerIntegrationTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final String DEAD_LETTER_QUEUE = UserDeactivatedHandler.QUEUE + ".dlq";
    private static final Duration PATIENCE = Duration.ofSeconds(10);

    @TestConfiguration(proxyBeanMethods = false)
    static class Controlled {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(MONDAY_10_AM);
        }

        @Bean
        @Primary
        FlakyCommandBus flakyCommandBus(CommandHandlerBus commandBus) {
            return new FlakyCommandBus(commandBus);
        }
    }

    static final class FlakyCommandBus implements CommandBus {

        private final CommandBus delegate;
        private final AtomicInteger failuresLeft = new AtomicInteger();
        private final AtomicInteger attempts = new AtomicInteger();

        FlakyCommandBus(CommandBus delegate) {
            this.delegate = delegate;
        }

        void failNext(int times) {
            failuresLeft.set(times);
        }

        int attempts() {
            return attempts.get();
        }

        void reset() {
            failuresLeft.set(0);
            attempts.set(0);
        }

        @Override
        public <R> R dispatch(Command<R> command) {
            attempts.incrementAndGet();
            if (failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
                throw new IllegalStateException("database hiccup");
            }
            return delegate.dispatch(command);
        }
    }

    @Autowired
    ReservationRepository reservations;

    @Autowired
    BookingPolicy bookingPolicy;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    OutboxProperties outboxProperties;

    @Autowired
    FlakyCommandBus commandBus;

    @Autowired
    List<Declarables> topologies;

    private final RabbitAdmin admin = new RabbitAdmin(RabbitTestBroker.connectionFactory());
    private final RabbitTemplate broker = new RabbitTemplate(RabbitTestBroker.connectionFactory());
    private final UUID administratorId = UUID.randomUUID();

    @BeforeEach
    @AfterEach
    void emptyTheQueues() {
        admin.purgeQueue(UserDeactivatedHandler.QUEUE, false);
        admin.purgeQueue(DEAD_LETTER_QUEUE, false);
        commandBus.reset();
    }

    private ReservationId booked(UUID organizerId, String start, String end) {
        var room = new RoomDetails(UUID.randomUUID(), "R101", "Dodo", 8, true, UUID.randomUUID(), "Ebène", MAURITIUS);
        var meeting = new MeetingDetails("Sprint planning", null, TUESDAY, LocalTime.parse(start),
                LocalTime.parse(end), 0);
        var reservation = Reservation.book(ReservationId.generate(), organizerId, room, meeting, List.of(),
                new Availability(new RoomAgenda(List.of()), new OrganizerAgenda(List.of(), 0)), bookingPolicy,
                MONDAY_10_AM);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> reservations.save(reservation));
        return reservation.snapshot().id();
    }

    private void announceDeactivation(UUID eventId, UUID userId) {
        new RabbitOutboxMessageSender(RabbitTestBroker.connectionFactory(), outboxProperties)
                .send(new OutboxMessage(eventId, "user.deactivated", 1, "user", userId, 1, MONDAY_10_AM,
                        "{\"userId\":\"" + userId + "\",\"deactivatedBy\":\"" + administratorId + "\"}"));
    }

    private UUID announceDeactivation(UUID userId) {
        var eventId = UUID.randomUUID();
        announceDeactivation(eventId, userId);
        return eventId;
    }

    private void sendRaw(Message message) {
        broker.send(outboxProperties.exchange(), "user.deactivated", message);
    }

    private String statusOf(ReservationId id) {
        return jdbc.queryForObject("select status from reservations where id = ?", String.class,
                id.value().toString());
    }

    private String cancelledByOf(ReservationId id) {
        return jdbc.queryForObject("select cancelled_by from reservations where id = ?", String.class,
                id.value().toString());
    }

    private int cancellationsInOutbox() {
        return jdbc.queryForObject("select count(*) from outbox_events where event_type = 'reservation.cancelled'",
                Integer.class);
    }

    private int processedEvents(UUID eventId) {
        return jdbc.queryForObject("select count(*) from processed_events where event_id = ? and consumer = ?",
                Integer.class, eventId.toString(), UserDeactivatedHandler.QUEUE);
    }

    private Message deadLetter() {
        return broker.receive(DEAD_LETTER_QUEUE, PATIENCE.toMillis());
    }

    @Test
    @DisplayName("declares a single-consumer queue bound to user.deactivated, dead-lettering to its own DLQ")
    void declaresTheTopology() {
        var declared = topologies.stream().flatMap(declarables -> declarables.getDeclarables().stream()).toList();

        assertThat(declared).filteredOn(Queue.class::isInstance).map(Queue.class::cast)
                .filteredOn(queue -> queue.getName().equals(UserDeactivatedHandler.QUEUE))
                .singleElement()
                .satisfies(queue -> {
                    assertThat(queue.isDurable()).isTrue();
                    assertThat(queue.getArguments())
                            .containsEntry("x-single-active-consumer", true)
                            .containsEntry("x-dead-letter-exchange", "meetspace.events.dlx")
                            .containsEntry("x-dead-letter-routing-key", UserDeactivatedHandler.QUEUE);
                });
        assertThat(declared).filteredOn(Binding.class::isInstance).map(Binding.class::cast)
                .extracting(Binding::getExchange, Binding::getRoutingKey, Binding::getDestination)
                .contains(tuple(outboxProperties.exchange(), "user.deactivated", UserDeactivatedHandler.QUEUE),
                        tuple("meetspace.events.dlx", UserDeactivatedHandler.QUEUE, DEAD_LETTER_QUEUE));
    }

    @Test
    @DisplayName("cancels the upcoming reservations of the deactivated organizer, in the name of the administrator")
    void cancelsTheUpcomingReservations() {
        var organizerId = UUID.randomUUID();
        var morning = booked(organizerId, "09:00", "10:00");
        var afternoon = booked(organizerId, "14:00", "15:00");
        var someoneElses = booked(UUID.randomUUID(), "09:00", "10:00");

        var eventId = announceDeactivation(organizerId);

        await().atMost(PATIENCE).untilAsserted(() -> assertThat(processedEvents(eventId)).isOne());
        assertThat(List.of(statusOf(morning), statusOf(afternoon))).containsOnly("CANCELLED");
        assertThat(List.of(cancelledByOf(morning), cancelledByOf(afternoon))).containsOnly(administratorId.toString());
        assertThat(statusOf(someoneElses)).isEqualTo("CONFIRMED");
        assertThat(cancellationsInOutbox()).isEqualTo(2);
    }

    @Test
    @DisplayName("handles a redelivered event once")
    void handlesARedeliveredEventOnce() {
        var organizerId = UUID.randomUUID();
        booked(organizerId, "09:00", "10:00");
        var eventId = announceDeactivation(organizerId);
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(processedEvents(eventId)).isOne());

        announceDeactivation(eventId, organizerId);
        var witness = announceDeactivation(UUID.randomUUID());
        await().atMost(PATIENCE).untilAsserted(() -> assertThat(processedEvents(witness)).isOne());

        assertThat(commandBus.attempts()).isEqualTo(2);
        assertThat(cancellationsInOutbox()).isOne();
        assertThat(broker.receive(DEAD_LETTER_QUEUE)).isNull();
    }

    @Test
    @DisplayName("retries a transient failure until the handling succeeds")
    void retriesUntilTheHandlingSucceeds() {
        var organizerId = UUID.randomUUID();
        var reservation = booked(organizerId, "09:00", "10:00");
        commandBus.failNext(2);

        var eventId = announceDeactivation(organizerId);

        await().atMost(PATIENCE).untilAsserted(() -> assertThat(processedEvents(eventId)).isOne());
        assertThat(commandBus.attempts()).isEqualTo(3);
        assertThat(statusOf(reservation)).isEqualTo("CANCELLED");
        assertThat(cancellationsInOutbox()).isOne();
    }

    @Test
    @DisplayName("dead-letters the event after three failed retries, leaving everything as it was")
    void deadLettersTheEventAfterThreeRetries() {
        var organizerId = UUID.randomUUID();
        var reservation = booked(organizerId, "09:00", "10:00");
        commandBus.failNext(Integer.MAX_VALUE);

        var eventId = announceDeactivation(organizerId);

        var deadLetter = deadLetter();
        assertThat(deadLetter).isNotNull();
        assertThat(deadLetter.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(commandBus.attempts()).isEqualTo(4);
        assertThat(processedEvents(eventId)).isZero();
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMED");
        assertThat(cancellationsInOutbox()).isZero();
    }

    private void assertDeadLetteredAtOnce(Message message) {
        sendRaw(message);

        var deadLetter = deadLetter();
        assertThat(deadLetter).isNotNull();
        assertThat(deadLetter.getBody()).isEqualTo(message.getBody());
        assertThat(commandBus.attempts()).isZero();
    }

    @Test
    @DisplayName("dead-letters at once a payload that is not JSON")
    void aPayloadThatIsNotJson() {
        assertDeadLetteredAtOnce(MessageBuilder.withBody("not json".getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .build());
    }

    @Test
    @DisplayName("dead-letters at once a payload without the deactivated user")
    void aPayloadWithoutTheUser() {
        assertDeadLetteredAtOnce(MessageBuilder.withBody(
                        ("{\"deactivatedBy\":\"" + administratorId + "\"}").getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .build());
    }

    @Test
    @DisplayName("dead-letters at once a message without an event id")
    void aMessageWithoutAnEventId() {
        assertDeadLetteredAtOnce(MessageBuilder.withBody(
                        ("{\"userId\":\"" + UUID.randomUUID() + "\",\"deactivatedBy\":\"" + administratorId
                                + "\"}").getBytes(StandardCharsets.UTF_8))
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .build());
    }

    @Test
    @DisplayName("dead-letters at once a schema version it does not know")
    void aSchemaVersionItDoesNotKnow() {
        assertDeadLetteredAtOnce(MessageBuilder.withBody(
                        ("{\"userId\":\"" + UUID.randomUUID() + "\",\"deactivatedBy\":\"" + administratorId
                                + "\"}").getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SEQUENCE, 1L)
                .setHeader(InboundEventListener.SCHEMA_VERSION, 2)
                .build());
    }
}
