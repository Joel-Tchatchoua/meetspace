package com.accenture.meetspace.reservation.domain.exceptions;

import com.accenture.meetspace.bootstrap.domain.NotFoundException;

public class NewOrganizerNotFoundException extends NotFoundException {

    public NewOrganizerNotFoundException(String username) {
        super("USER_NOT_FOUND", "User " + username + " not found");
    }
}
