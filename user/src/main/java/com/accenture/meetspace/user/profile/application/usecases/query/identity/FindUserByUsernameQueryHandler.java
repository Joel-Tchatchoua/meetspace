package com.accenture.meetspace.user.profile.application.usecases.query.identity;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.user.profile.application.port.out.reader.UserReader;

import java.util.Optional;

public class FindUserByUsernameQueryHandler implements QueryHandler<FindUserByUsernameQuery, Optional<UserIdentity>> {

    private final UserReader userReader;

    public FindUserByUsernameQueryHandler(UserReader userReader) {
        this.userReader = userReader;
    }

    @Override
    public Optional<UserIdentity> handle(FindUserByUsernameQuery query) {
        return userReader.findIdentityByUsername(query.username());
    }
}
