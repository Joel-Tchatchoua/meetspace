package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;

import java.util.UUID;

public record ReservationSummary(UUID id, ReservationStatus status, String title, BookedRoomView room,
                                 BookedSiteView site, LocalizedInstant start, LocalizedInstant end,
                                 ParticipantView organizer, int attendeeCount) {
}
