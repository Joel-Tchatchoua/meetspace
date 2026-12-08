package com.accenture.meetspace.bootstrap.reservationservice.adapters;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.UUID;

@HttpExchange(url = "/api/v1", accept = "application/json")
@ClientRegistrationId(ServiceClientsConfiguration.CLIENT_REGISTRATION)
public interface RoomServiceClient {

    @GetExchange("/rooms/{id}")
    Room room(@PathVariable UUID id);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Room(UUID id, String code, String name, int capacity, String status, Site site) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Site(UUID id, String name, String timeZone) {
    }
}
