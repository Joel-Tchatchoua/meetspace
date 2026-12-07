package com.accenture.meetspace.reservation.units.stubs;

import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.domain.exceptions.RoomServiceUnavailableException;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryRoomCatalog implements RoomCatalog {

    private final Map<UUID, RoomDetails> rooms = new ConcurrentHashMap<>();
    private volatile boolean available = true;

    public void add(RoomDetails room) {
        rooms.put(room.roomId(), room);
    }

    public void remove(UUID roomId) {
        rooms.remove(roomId);
    }

    public void goDown() {
        available = false;
    }

    public void comeBack() {
        available = true;
    }

    @Override
    public Optional<RoomDetails> findById(UUID roomId) {
        if (!available) {
            throw new RoomServiceUnavailableException();
        }
        return Optional.ofNullable(rooms.get(roomId));
    }
}
