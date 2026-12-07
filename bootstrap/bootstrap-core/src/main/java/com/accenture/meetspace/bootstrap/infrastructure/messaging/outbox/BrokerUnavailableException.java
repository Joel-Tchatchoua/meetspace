package com.accenture.meetspace.bootstrap.infrastructure.messaging.outbox;

public class BrokerUnavailableException extends RuntimeException {

    public BrokerUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
