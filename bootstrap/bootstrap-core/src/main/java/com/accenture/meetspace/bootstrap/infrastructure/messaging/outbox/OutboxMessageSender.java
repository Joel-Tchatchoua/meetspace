package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

public interface OutboxMessageSender {

    void send(OutboxMessage message) throws BrokerUnavailableException;
}
