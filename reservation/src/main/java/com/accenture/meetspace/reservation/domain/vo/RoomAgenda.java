package com.accenture.meetspace.reservation.domain.vo;

import java.util.List;

public record RoomAgenda(List<TimeSlot> bookings) {

    public RoomAgenda {
        bookings = List.copyOf(bookings);
    }

    public boolean isFree(TimeSlot slot) {
        return bookings.stream().noneMatch(slot::overlaps);
    }
}
