package com.accenture.meetspace.reservation.domain.vo;

import java.time.ZoneId;
import java.util.UUID;

public record RoomDetails(UUID roomId, String code, String name, int capacity, boolean active, UUID siteId,
                          String siteName, ZoneId timeZone) {

    public boolean canHost(int attendees) {
        return attendees <= capacity;
    }

    public RoomCopy copy() {
        return new RoomCopy(roomId, code, name, siteId, siteName, timeZone);
    }
}
