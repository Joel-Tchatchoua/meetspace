package com.accenture.meetspace.bootstrap.reservationservice.adapters;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@HttpExchange(url = "/api/v1/users", accept = "application/json")
@ClientRegistrationId(ServiceClientsConfiguration.CLIENT_REGISTRATION)
public interface UserServiceClient {

    @GetExchange("/by-username/{username}")
    UserIdentity byUsername(@PathVariable String username);

    @GetExchange("/usernames")
    Map<UUID, String> usernames(@RequestParam Set<UUID> ids);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UserIdentity(UUID id, String username, boolean active) {
    }
}
