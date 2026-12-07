package com.accenture.meetspace.room.application.usecases.query.schedule;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record RoomScheduleView(UUID roomId, LocalDate date, String timeZone, List<BusySlot> busy) {

    public RoomScheduleView {
        busy = List.copyOf(busy);
    }

    public record BusySlot(Instant start, Instant end, OffsetDateTime localStart, OffsetDateTime localEnd) {
    }
}
