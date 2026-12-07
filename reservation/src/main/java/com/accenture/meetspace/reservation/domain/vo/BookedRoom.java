package com.accenture.meetspace.reservation.domain.vo;

import java.time.ZoneId;
import java.util.UUID;

public record BookedRoom(UUID roomId, UUID siteId, String roomCode, String roomName, String siteName,
                         ZoneId siteTimeZone) {
}
