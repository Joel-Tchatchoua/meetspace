package com.accenture.meetspace.user.profile.application.usecases.query.identity;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.Query;

import java.util.Optional;

public record FindUserByUsernameQuery(String username) implements Query<Optional<UserIdentity>> {

    public FindUserByUsernameQuery {
        if (username == null || username.isBlank()) {
            throw new InvalidQueryException("username", "must not be blank");
        }
    }
}
