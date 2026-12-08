package com.accenture.meetspace.bootstrap.userservice.adapters;

import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.UUID;

@HttpExchange(url = "/api/v1", accept = "application/json")
@ClientRegistrationId(ServiceClientsConfiguration.CLIENT_REGISTRATION)
public interface RoomServiceClient {

    @GetExchange("/sites/{id}")
    ResponseEntity<Void> site(@PathVariable UUID id);
}
