package com.accenture.meetspace.user.profile.application.usecases.query.identity;

import java.util.UUID;

public record UserIdentity(UUID id, String username, boolean active) {
}
