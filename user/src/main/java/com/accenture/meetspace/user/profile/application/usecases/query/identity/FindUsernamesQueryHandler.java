package com.accenture.meetspace.user.profile.application.usecases.query.identity;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.user.profile.application.port.out.reader.UserReader;

import java.util.Map;
import java.util.UUID;

public class FindUsernamesQueryHandler implements QueryHandler<FindUsernamesQuery, Map<UUID, String>> {

    private final UserReader userReader;

    public FindUsernamesQueryHandler(UserReader userReader) {
        this.userReader = userReader;
    }

    @Override
    public Map<UUID, String> handle(FindUsernamesQuery query) {
        if (query.userIds().isEmpty()) {
            return Map.of();
        }
        return userReader.usernamesOf(query.userIds());
    }
}
