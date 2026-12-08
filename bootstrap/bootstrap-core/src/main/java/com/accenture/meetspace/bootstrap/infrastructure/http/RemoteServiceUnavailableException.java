package com.accenture.meetspace.bootstrap.infrastructure.http;

public class RemoteServiceUnavailableException extends RuntimeException {

    public RemoteServiceUnavailableException(String service, Throwable cause) {
        super(service + " is unavailable", cause);
    }
}
