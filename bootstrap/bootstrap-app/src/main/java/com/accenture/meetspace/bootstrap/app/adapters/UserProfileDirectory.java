package com.accenture.meetspace.bootstrap.app.adapters;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.vo.Invitee;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUserByUsernameQuery;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUsernamesQuery;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class UserProfileDirectory implements UserDirectory {

    private final QueryBus queryBus;

    public UserProfileDirectory(@Lazy QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public Optional<Invitee> findByUsername(String username) {
        return queryBus.ask(new FindUserByUsernameQuery(username))
                .map(user -> new Invitee(user.username(), user.id(), user.active()));
    }

    @Override
    public Map<UUID, String> usernamesOf(Set<UUID> userIds) {
        return queryBus.ask(new FindUsernamesQuery(userIds));
    }
}
