package com.accenture.meetspace.reservation.application.usecases.query.reservation.get;

import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.BookedRoomView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.BookedSiteView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.LocalizedInstant;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ParticipantView;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReservationView(UUID id, ReservationStatus status, String title, String description,
                              BookedRoomView room, BookedSiteView site, LocalizedInstant start, LocalizedInstant end,
                              ParticipantView organizer, List<AttendeeView> attendees, int externalGuests,
                              int attendeeCount, CancellationView cancellation, CheckInView checkIn) {

    public record CancellationView(UUID cancelledBy, String reason) {
    }

    public record CheckInView(UUID checkedInBy, Instant checkedInAt) {
    }
}
