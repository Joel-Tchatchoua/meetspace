package com.accenture.meetspace.reservation.integration.inbound;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.EventSubscription;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventHandler;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventListener;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.Inbox;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.UnreadableEventException;
import com.accenture.meetspace.bootstrap.test.integration.JpaIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JpaIntegrationTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("InboundEventListener")
class InboundEventListenerTest {

    private static final String QUEUE = "test.room-renamed";
    private static final String EVENT_TYPE = "room.renamed";

    record RoomRenamed(UUID roomId, String name) {
    }

    static final class RecordingHandler extends InboundEventHandler<RoomRenamed> {

        private final List<RoomRenamed> handled = new ArrayList<>();
        private final List<Long> sequences = new ArrayList<>();
        private RuntimeException failure;

        RecordingHandler() {
            super(EVENT_TYPE, 2, RoomRenamed.class);
        }

        @Override
        protected void validate(RoomRenamed event) {
            if (event.roomId() == null) {
                throw unreadable("its payload lacks roomId");
            }
        }

        @Override
        protected void handle(InboundEvent<RoomRenamed> event) {
            if (failure != null) {
                throw failure;
            }
            handled.add(event.payload());
            sequences.add(event.sequence());
        }
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    private final RecordingHandler handler = new RecordingHandler();
    private final RecordingDeletionHandler deletionHandler = new RecordingDeletionHandler();
    private InboundEventListener listener;

    record RoomDeleted(UUID roomId) {
    }

    static final class RecordingDeletionHandler extends InboundEventHandler<RoomDeleted> {

        private final List<RoomDeleted> handled = new ArrayList<>();

        RecordingDeletionHandler() {
            super("room.deleted", 1, RoomDeleted.class);
        }

        @Override
        protected void handle(InboundEvent<RoomDeleted> event) {
            handled.add(event.payload());
        }
    }

    @BeforeEach
    void setUp() {
        listener = new InboundEventListener(new EventSubscription(QUEUE, handler, deletionHandler),
                new Inbox(jdbc, transactionManager, Clock.systemUTC()), JsonMapper.builder().build());
    }

    private static Message message(String body) {
        var message = MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SCHEMA_VERSION, 2)
                .setHeader(InboundEventListener.SEQUENCE, 42L)
                .build();
        message.getMessageProperties().setReceivedRoutingKey(EVENT_TYPE);
        return message;
    }

    private static String renamed(UUID roomId) {
        return "{\"roomId\":\"" + roomId + "\",\"name\":\"Dodo\"}";
    }

    private int processed(String messageId) {
        return jdbc.queryForObject("select count(*) from processed_events where event_id = ? and consumer = ?",
                Integer.class, messageId, QUEUE);
    }

    @Test
    @DisplayName("hands the payload to the handler and records the event in the inbox")
    void handsThePayloadToTheHandler() {
        var roomId = UUID.randomUUID();
        var message = message(renamed(roomId));

        listener.onMessage(message);

        assertThat(handler.handled).containsExactly(new RoomRenamed(roomId, "Dodo"));
        assertThat(handler.sequences).containsExactly(42L);
        assertThat(processed(message.getMessageProperties().getMessageId())).isOne();
    }

    @Test
    @DisplayName("hands each event type of the queue to its own handler")
    void handsEachEventTypeToItsOwnHandler() {
        var roomId = UUID.randomUUID();
        var deletion = MessageBuilder.withBody(("{\"roomId\":\"" + roomId + "\"}").getBytes(StandardCharsets.UTF_8))
                .setMessageId(UUID.randomUUID().toString())
                .setHeader(InboundEventListener.SCHEMA_VERSION, 1)
                .setHeader(InboundEventListener.SEQUENCE, 43L)
                .build();
        deletion.getMessageProperties().setReceivedRoutingKey("room.deleted");

        listener.onMessage(message(renamed(roomId)));
        listener.onMessage(deletion);

        assertThat(handler.handled).hasSize(1);
        assertThat(deletionHandler.handled).containsExactly(new RoomDeleted(roomId));
    }

    @Test
    @DisplayName("ignores a redelivery of an event already handled")
    void ignoresARedelivery() {
        var message = message(renamed(UUID.randomUUID()));

        listener.onMessage(message);
        listener.onMessage(message);

        assertThat(handler.handled).hasSize(1);
    }

    @Test
    @DisplayName("lets a handling failure through, without recording the event, so that it is retried")
    void letsAHandlingFailureThrough() {
        var message = message(renamed(UUID.randomUUID()));
        handler.failure = new IllegalStateException("database hiccup");

        assertThatThrownBy(() -> listener.onMessage(message)).isSameAs(handler.failure);

        assertThat(processed(message.getMessageProperties().getMessageId())).isZero();
    }

    @Nested
    @DisplayName("refuses as unreadable, before touching the inbox,")
    class RefusesAsUnreadable {

        private void assertUnreadable(Message message, String reason) {
            assertThatThrownBy(() -> listener.onMessage(message))
                    .isInstanceOf(UnreadableEventException.class)
                    .hasMessageContaining(reason);
            assertThat(handler.handled).isEmpty();
            assertThat(jdbc.queryForObject("select count(*) from processed_events", Integer.class)).isZero();
        }

        @Test
        @DisplayName("a message of an event type no handler of the queue handles")
        void aMessageOfAnUnhandledType() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().setReceivedRoutingKey("room.closed");

            assertUnreadable(message, "no handler of " + QUEUE);
        }

        @Test
        @DisplayName("a message without sequence")
        void aMessageWithoutSequence() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().getHeaders().remove(InboundEventListener.SEQUENCE);

            assertUnreadable(message, "sequence null");
        }

        @Test
        @DisplayName("a message without an id")
        void aMessageWithoutAnId() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().setMessageId(null);

            assertUnreadable(message, "no message id");
        }

        @Test
        @DisplayName("a message whose id is not a UUID")
        void aMessageWhoseIdIsNotAUuid() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().setMessageId("42");

            assertUnreadable(message, "is not a UUID");
        }

        @Test
        @DisplayName("another schema version")
        void anotherSchemaVersion() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().setHeader(InboundEventListener.SCHEMA_VERSION, 1);

            assertUnreadable(message, "schema version 1");
        }

        @Test
        @DisplayName("a message without schema version")
        void aMessageWithoutSchemaVersion() {
            var message = message(renamed(UUID.randomUUID()));
            message.getMessageProperties().getHeaders().remove(InboundEventListener.SCHEMA_VERSION);

            assertUnreadable(message, "schema version null");
        }

        @Test
        @DisplayName("a payload that is not JSON")
        void aPayloadThatIsNotJson() {
            assertUnreadable(message("not json"), "not valid JSON");
        }

        @Test
        @DisplayName("an empty payload")
        void anEmptyPayload() {
            assertUnreadable(message("null"), "payload is empty");
        }

        @Test
        @DisplayName("a payload the handler finds invalid")
        void aPayloadTheHandlerFindsInvalid() {
            assertUnreadable(message("{\"name\":\"Dodo\"}"), "lacks roomId");
        }
    }
}
