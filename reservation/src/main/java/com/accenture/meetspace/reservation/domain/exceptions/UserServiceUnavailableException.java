package com.accenture.meetspace.reservation.domain.exceptions;

public class UserServiceUnavailableException extends ServiceUnavailableException {

    public UserServiceUnavailableException() {
        super("USER_SERVICE_UNAVAILABLE", "The user directory is not available");
    }
}
