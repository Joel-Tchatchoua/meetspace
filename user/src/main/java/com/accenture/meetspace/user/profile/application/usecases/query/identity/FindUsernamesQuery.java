package com.accenture.meetspace.user.profile.application.usecases.query.identity;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.Query;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record FindUsernamesQuery(Set<UUID> userIds) implements Query<Map<UUID, String>> {

    public FindUsernamesQuery {
        if (userIds == null || userIds.stream().anyMatch(Objects::isNull)) {
            throw new InvalidQueryException("userIds", "must not be null nor hold null");
        }
        userIds = Set.copyOf(userIds);
    }
}
