package com.accenture.meetspace.reservation.integration.outbox;

import com.accenture.meetspace.bootstrap.domain.DomainEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.JpaOutboxEventStore;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxConfiguration;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox.OutboxDomainEventPublisher;
import com.accenture.meetspace.bootstrap.infrastructure.observability.TraceContextPropagation;
import com.accenture.meetspace.bootstrap.test.integration.JpaIntegrationTest;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.events.ReservationCancelled;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.domain.events.ReservationRescheduled;
import com.accenture.meetspace.reservation.domain.events.ReservationTransferred;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCancelledTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationCreatedTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationRescheduledTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.messaging.ReservationTransferredTranslator;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.mappers.ReservationModelMapper;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.repositories.JpaReservationRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JpaIntegrationTest
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
@Import({OutboxConfiguration.class, JpaOutboxEventStore.class, OutboxDomainEventPublisher.class,
        TraceContextPropagation.class,
        ReservationCreatedTranslator.class, ReservationRescheduledTranslator.class,
        ReservationCancelledTranslator.class, ReservationTransferredTranslator.class, JpaReservationRepository.class,
        ReservationModelMapper.class})
@DisplayName("OutboxDomainEventPublisher")
class OutboxDomainEventPublisherTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final BookingPolicy POLICY = new BookingPolicy(Duration.ofMinutes(15), Duration.ofHours(4),
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(8, 0), LocalTime.of(19, 0), 4);

    @Autowired
    OutboxDomainEventPublisher publisher;

    @Autowired
    JpaReservationRepository repository;

    @Autowired
    EntityManager entityManager;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper jsonMapper;

    private static Reservation booked() {
        var room = new RoomDetails(UUID.randomUUID(), "R101", "Dodo", 8, true, UUID.randomUUID(), "Ebène", MAURITIUS);
        var meeting = new MeetingDetails("Sprint planning", null, LocalDate.of(2026, 11, 3), LocalTime.of(9, 0),
                LocalTime.of(10, 0), 0);
        var nothingBooked = new Availability(new RoomAgenda(List.of()), new OrganizerAgenda(List.of(), 0));
        return Reservation.book(ReservationId.generate(), UUID.randomUUID(), room, meeting, List.of(), nothingBooked,
                POLICY, MONDAY_10_AM);
    }

    private void bookAndPublish(Reservation reservation) {
        repository.save(reservation);
        publisher.publish(reservation.pullDomainEvents());
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    @DisplayName("records the event in the outbox with its contract, ready to be relayed")
    void recordsTheEventInTheOutbox() {
        var reservation = booked();
        var event = (ReservationCreated) reservation.pullDomainEvents().getFirst();
        repository.save(reservation);

        publisher.publish(List.of(event));
        entityManager.flush();

        var row = jdbc.queryForMap("select * from outbox_events");
        assertThat(row.get("event_id")).isEqualTo(event.eventId().toString());
        assertThat(row.get("event_type")).isEqualTo("reservation.created");
        assertThat(row.get("schema_version")).isEqualTo(1);
        assertThat(row.get("entity_type")).isEqualTo("reservation");
        assertThat(row.get("trace_context")).as("no trace is active outside a request").isNull();
        assertThat(row.get("entity_id")).isEqualTo(event.reservationId().toString());
        assertThat(jdbc.queryForObject("select occurred_on from outbox_events", Timestamp.class).toInstant())
                .isEqualTo(MONDAY_10_AM);
        assertThat((Long) row.get("sequence")).isPositive();
        assertThat(row.get("published_at")).isNull();
        assertThat(row.get("attempts")).isEqualTo(0);
        assertThat(jsonMapper.readValue((String) row.get("payload"), ReservationCreatedTranslator.Payload.class))
                .isEqualTo(new ReservationCreatedTranslator.Payload(event.reservationId(), event.organizerId(),
                        event.roomId(), event.start(), event.end()));
    }

    @Test
    @DisplayName("records every reservation event under its own type, in the order they occurred")
    void recordsEveryReservationEvent() {
        var reservationId = UUID.randomUUID();
        var roomId = UUID.randomUUID();
        var start = MONDAY_10_AM.plusSeconds(86_400);
        var end = start.plusSeconds(3_600);

        publisher.publish(List.of(
                new ReservationCreated(UUID.randomUUID(), MONDAY_10_AM, reservationId, UUID.randomUUID(), roomId,
                        start, end),
                new ReservationRescheduled(UUID.randomUUID(), MONDAY_10_AM.plusSeconds(1), reservationId, roomId,
                        start.plusSeconds(1_800), end.plusSeconds(1_800)),
                new ReservationTransferred(UUID.randomUUID(), MONDAY_10_AM.plusSeconds(2), reservationId, roomId,
                        start.plusSeconds(1_800), end.plusSeconds(1_800), UUID.randomUUID(), UUID.randomUUID()),
                new ReservationCancelled(UUID.randomUUID(), MONDAY_10_AM.plusSeconds(3), reservationId, roomId,
                        start.plusSeconds(1_800), end.plusSeconds(1_800), UUID.randomUUID())));
        entityManager.flush();

        assertThat(jdbc.queryForList("select event_type from outbox_events where entity_id = ? order by sequence",
                String.class, reservationId.toString()))
                .containsExactly("reservation.created", "reservation.rescheduled", "reservation.transferred",
                        "reservation.cancelled");
    }

    @Test
    @DisplayName("refuses an event that no translator knows, so that no event is ever lost silently")
    void refusesAnUnknownEvent() {
        record Unknown(UUID eventId, Instant occurredOn) implements DomainEvent {
        }

        assertThatThrownBy(() -> publisher.publish(List.of(new Unknown(UUID.randomUUID(), MONDAY_10_AM))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No integration translator registered");
    }

    @Nested
    @DisplayName("outside of a test transaction")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    class AtomicWithTheBooking {

        @Test
        @DisplayName("commits the event together with the reservation")
        void commitsTogether() {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> bookAndPublish(booked()));

            assertThat(count("reservations")).isEqualTo(1);
            assertThat(count("outbox_events")).isEqualTo(1);
        }

        @Test
        @DisplayName("rolls the event back together with the reservation")
        void rollsBackTogether() {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                bookAndPublish(booked());
                status.setRollbackOnly();
            });

            assertThat(count("reservations")).isZero();
            assertThat(count("outbox_events")).isZero();
        }

        @Test
        @DisplayName("refuses to publish without a transaction to join")
        void refusesToPublishWithoutATransaction() {
            var events = booked().pullDomainEvents();

            assertThatThrownBy(() -> publisher.publish(events))
                    .isInstanceOf(IllegalTransactionStateException.class);
            assertThat(count("outbox_events")).isZero();
        }
    }
}
