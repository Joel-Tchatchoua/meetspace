package com.accenture.meetspace.bootstrap.userservice.adapters;

import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteCall;
import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteServiceUnavailableException;
import com.accenture.meetspace.user.profile.application.port.out.site.SiteCatalog;
import com.accenture.meetspace.user.profile.domain.exceptions.ExternalServiceUnavailableException;

import java.util.UUID;

public class HttpSiteCatalog implements SiteCatalog {

    private static final String ROOM_SERVICE = "The room service";

    private final RoomServiceClient client;
    private final RemoteCall remoteCall = new RemoteCall("room-service");

    public HttpSiteCatalog(RoomServiceClient client) {
        this.client = client;
    }

    @Override
    public boolean exists(UUID siteId) {
        try {
            return remoteCall.find(() -> client.site(siteId)).isPresent();
        } catch (RemoteServiceUnavailableException unavailable) {
            var exception = new ExternalServiceUnavailableException(ROOM_SERVICE);
            exception.initCause(unavailable);
            throw exception;
        }
    }
}
