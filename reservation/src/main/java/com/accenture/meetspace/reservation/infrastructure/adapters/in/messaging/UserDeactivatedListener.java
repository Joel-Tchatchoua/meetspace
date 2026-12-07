package com.accenture.meetspace.reservation.infrastructure.adapters.in.messaging;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbox.Inbox;
import com.accenture.meetspace.reservation.application.usecases.command.cancelupcoming.CancelUpcomingReservationsCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

public class UserDeactivatedListener implements MessageListener {

    public static final String QUEUE = "reservation.user-deactivated";
    public static final String EVENT_TYPE = "user.deactivated";

    private static final Logger LOGGER = LoggerFactory.getLogger(UserDeactivatedListener.class);
    private static final String SCHEMA_VERSION = "schema_version";
    private static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final Inbox inbox;
    private final CommandBus commandBus;
    private final JsonMapper jsonMapper;

    public UserDeactivatedListener(Inbox inbox, CommandBus commandBus, JsonMapper jsonMapper) {
        this.inbox = inbox;
        this.commandBus = commandBus;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void onMessage(Message message) {
        var eventId = eventIdOf(message);
        var event = eventOf(message);
        var command = new CancelUpcomingReservationsCommand(event.userId(), event.deactivatedBy());
        var handled = inbox.consumeOnce(eventId, QUEUE, () -> {
            var response = commandBus.dispatch(command);
            LOGGER.info("Cancelled {} upcoming reservation(s) of deactivated user {}",
                    response.cancelledReservationIds().size(), event.userId());
        });
        if (!handled) {
            LOGGER.info("Skipped event {} {}: already processed", EVENT_TYPE, eventId);
        }
    }

    private static UUID eventIdOf(Message message) {
        var messageId = message.getMessageProperties().getMessageId();
        if (messageId == null) {
            throw unreadable("it has no message id");
        }
        try {
            return UUID.fromString(messageId);
        } catch (IllegalArgumentException notAUuid) {
            throw unreadable("its message id " + messageId + " is not a UUID");
        }
    }

    private UserDeactivated eventOf(Message message) {
        Object version = message.getMessageProperties().getHeader(SCHEMA_VERSION);
        if (!(version instanceof Number number) || number.intValue() != SUPPORTED_SCHEMA_VERSION) {
            throw unreadable("schema version " + version + " is not supported");
        }
        UserDeactivated event;
        try {
            event = jsonMapper.readValue(message.getBody(), UserDeactivated.class);
        } catch (JacksonException malformed) {
            throw unreadable("its payload is not valid JSON: " + malformed.getOriginalMessage());
        }
        if (event == null || event.userId() == null || event.deactivatedBy() == null) {
            throw unreadable("its payload lacks userId or deactivatedBy");
        }
        return event;
    }

    private static AmqpRejectAndDontRequeueException unreadable(String reason) {
        return new AmqpRejectAndDontRequeueException("Cannot read " + EVENT_TYPE + ": " + reason);
    }

    record UserDeactivated(UUID userId, UUID deactivatedBy) {
    }
}
