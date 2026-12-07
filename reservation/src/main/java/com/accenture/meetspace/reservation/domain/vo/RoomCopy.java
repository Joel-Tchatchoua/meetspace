package com.accenture.meetspace.reservation.domain.vo;

import java.time.ZoneId;
import java.util.UUID;

public record RoomCopy(UUID roomId, String roomCode, String roomName, UUID siteId, String siteName,
                       ZoneId timeZone) {
}
