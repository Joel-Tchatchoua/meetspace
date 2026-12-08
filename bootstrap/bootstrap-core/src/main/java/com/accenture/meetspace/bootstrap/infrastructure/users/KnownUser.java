package com.accenture.meetspace.bootstrap.infrastructure.users;

import java.util.UUID;

public record KnownUser(UUID id, String username, boolean active) {
}
