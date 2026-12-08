package com.accenture.meetspace.bootstrap.reservationservice.adapters;

import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteCall;
import com.accenture.meetspace.bootstrap.infrastructure.http.RemoteServiceUnavailableException;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.domain.exceptions.RoomServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;

import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

public class HttpRoomCatalog implements RoomCatalog {

    private static final String ACTIVE = "ACTIVE";

    private final RoomServiceClient client;
    private final RemoteCall remoteCall = new RemoteCall("room-service");

    public HttpRoomCatalog(RoomServiceClient client) {
        this.client = client;
    }

    @Override
    public Optional<RoomDetails> findById(UUID roomId) {
        try {
            return remoteCall.find(() -> client.room(roomId)).map(HttpRoomCatalog::toDetails);
        } catch (RemoteServiceUnavailableException unavailable) {
            var exception = new RoomServiceUnavailableException();
            exception.initCause(unavailable);
            throw exception;
        }
    }

    private static RoomDetails toDetails(RoomServiceClient.Room room) {
        return new RoomDetails(room.id(), room.code(), room.name(), room.capacity(), ACTIVE.equals(room.status()),
                room.site().id(), room.site().name(), ZoneId.of(room.site().timeZone()));
    }
}
