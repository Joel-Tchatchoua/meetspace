package com.accenture.meetspace.bootstrap.infrastructure.users;

import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventHandler;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

public class KnownUserHandler extends InboundEventHandler<KnownUserHandler.UserState> {

    private final boolean active;
    private final KnownUsers knownUsers;

    private KnownUserHandler(String eventType, boolean active, KnownUsers knownUsers) {
        super(eventType, 1, UserState.class);
        this.active = active;
        this.knownUsers = knownUsers;
    }

    public static List<InboundEventHandler<?>> all(KnownUsers knownUsers) {
        return List.of(
                new KnownUserHandler("user.registered", true, knownUsers),
                new KnownUserHandler("user.activated", true, knownUsers),
                new KnownUserHandler("user.deactivated", false, knownUsers));
    }

    @Override
    protected void validate(UserState state) {
        if (state.userId() == null || state.username() == null || state.username().isBlank()) {
            throw unreadable("its payload lacks userId or username");
        }
    }

    @Override
    protected void handle(InboundEvent<UserState> event) {
        var state = event.payload();
        knownUsers.apply(new KnownUser(state.userId(), state.username(), active), event.sequence());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserState(UUID userId, String username) {
    }
}
